package com.neu.shiheng.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 端侧小模型输出的容错解析与本地词库融合（纯 Kotlin，可单测）。
 *
 * 小模型（如 Qwen3-0.6B）输出并不稳定：可能是顶层数组也可能包成 {"foods":[...]}，常带 markdown 代码围栏，
 * 枚举值也可能写成 LOW / SNACK 之类近义词，还可能漏掉句中的常见食物。
 * 因此这里做三件事：
 *  1) 容错抽取 JSON 与字段归一化；
 *  2) 用本地词库校准类别（词库精确命中优先；长词线索与模型冲突时以词库为准）；
 *  3) 以小模型结果补充规则引擎没认出的长尾菜名，常见食物仍按词库拆分计入各维度。
 */
object ModelOutput {

    private val GENERIC_NAMES = setOf(
        "食物", "东西", "主食", "蔬菜", "水果", "肉类", "鱼虾肉类", "蛋类", "奶类",
        "豆制品", "坚果", "饮品", "饮料", "零食", "零食甜点", "甜点", "菜品", "餐食"
    )
    private val PLAIN_WATER = Regex("^(温|热|凉|冰|冷)?(白)?(开)?水$|^(矿泉水|纯净水|凉白开|白开水|温水|热水|冰水|自来水)$")
    private val FENCE = Regex("```(?:json|JSON)?")

    fun isPlainWater(name: String): Boolean = PLAIN_WATER.matches(name.trim())

    /**
     * raw: 模型原始输出；original: 用户原句；idPrefix/now 用于生成条目 id。
     * 返回 null 表示输出中找不到可用 JSON（调用方应整体降级到规则引擎）。
     */
    fun parse(
        raw: String,
        original: String,
        idPrefix: String = "m",
        now: Long = System.currentTimeMillis()
    ): ParseResult? {
        val items = extractItems(raw) ?: return null
        val rule = LocalParser.parse(original)

        val modelFoods = mutableListOf<FoodItem>()
        val seen = mutableSetOf<String>()
        var seq = 0
        for (it in items.take(30)) {
            val name = cleanName(it.optString("name"))
            if (name.isBlank() || name in GENERIC_NAMES || isPlainWater(name)) continue
            if (!seen.add(name)) continue
            val cat = resolveCat(name, it.optString("cat")) ?: continue
            val quantity = it.optString("quantity").trim().take(12)
            val meal = parseMeal(it.optString("meal"))
            val level = levelFromQuantity(quantity) ?: parseLevel(it.optString("level"))
            val method = resolveMethod(name, it.optString("method"), original)
            val confidence = when (it.optString("confidence").trim().lowercase(Locale.US)) {
                "high", "高" -> "high"
                "low", "低" -> "low"
                "medium", "中" -> "medium"
                else -> if (quantity.isNotBlank()) "medium" else "low"
            }
            modelFoods.add(FoodItem("$idPrefix${now}_${seq++}", name, cat, meal, level, method, confidence))
        }

        // 规则引擎能拆出的混合菜（如 青椒肉丝 → 青椒 + 肉丝）按食材分别计入各维度；
        // 小模型命中的同名条目只用来补全做法、程度；只有与规则结果完全不重叠的长尾菜名才新增。
        val out = rule.foods.toMutableList()
        val dominantMeal = rule.foods.map { it.meal }.filter { it != Meal.UNKNOWN }.distinct().singleOrNull()
        for (m in modelFoods) {
            val idx = out.indexOfFirst { it.name == m.name }
            if (idx >= 0) {
                val r = out[idx]
                out[idx] = r.copy(
                    meal = if (r.meal == Meal.UNKNOWN) m.meal else r.meal,
                    method = r.method.ifBlank { m.method },
                    level = if (r.level == Level.NORMAL && m.level != Level.NORMAL) m.level else r.level,
                    confidence = maxConfidence(r.confidence, m.confidence)
                )
                continue
            }
            val overlap = out.any { r -> r.name.contains(m.name) || m.name.contains(r.name) }
            if (overlap) continue
            out.add(if (m.meal == Meal.UNKNOWN && dominantMeal != null) m.copy(meal = dominantMeal) else m)
        }
        // 感官由规则引擎确定，保证稳定
        return ParseResult(out, rule.sensory)
    }

    // ---------- 输出抽取 ----------

    private fun extractItems(raw: String): List<JSONObject>? {
        var s = raw
        val endThink = s.lastIndexOf("</think>")
        if (endThink >= 0) s = s.substring(endThink + "</think>".length)
        s = s.replace(FENCE, "")
        val firstBracket = s.indexOf('[')
        val firstBrace = s.indexOf('{')
        val start = listOf(firstBracket, firstBrace).filter { it >= 0 }.minOrNull() ?: return null
        val isArray = s[start] == '['
        val close = if (isArray) s.lastIndexOf(']') else s.lastIndexOf('}')
        if (close <= start) return null
        val jsonText = s.substring(start, close + 1)
        val objs = mutableListOf<JSONObject>()
        if (isArray) {
            val arr = runCatching { JSONArray(jsonText) }.getOrNull() ?: return null
            collectObjects(arr, objs)
            return objs
        }
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("foods") ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("data") ?: firstArray(obj)
        if (arr != null) {
            collectObjects(arr, objs)
            return objs
        }
        if (obj.has("name")) objs.add(obj)
        return objs
    }

    private fun collectObjects(arr: JSONArray, out: MutableList<JSONObject>) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o != null) {
                out.add(o)
            } else {
                // 容忍 ["米饭", "鸡蛋"] 这类纯字符串数组
                val str = arr.optString(i).trim()
                if (str.isNotEmpty()) runCatching { out.add(JSONObject().put("name", str)) }
            }
        }
    }

    private fun firstArray(obj: JSONObject): JSONArray? {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val v = obj.opt(keys.next())
            if (v is JSONArray) return v
        }
        return null
    }

    // ---------- 字段归一化 ----------

    private fun cleanName(raw: String): String =
        raw.replace(Regex("[\\u0000-\\u001F\\u007F\"'`“”‘’]"), "").trim().trimEnd('。', '，', ',', '、').take(20)

    private fun cleanMethod(raw: String): String =
        raw.replace(Regex("[\\u0000-\\u001F\\u007F\"'`“”‘’\\s]"), "").take(6)

    private fun maxConfidence(a: String, b: String): String {
        val rank = mapOf("low" to 0, "medium" to 1, "high" to 2)
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }

    /**
     * 做法只接受“真实做法词 + 原句里确实出现过”，否则小模型容易把菜名或臆测当成做法
     * （实测出现过 酸奶→做法“酸奶”、牛肉面→做法“蒸”）；此时退回从菜名本身识别（清蒸鲈鱼→清蒸）。
     */
    private fun resolveMethod(name: String, rawMethod: String, original: String): String {
        val m = cleanMethod(rawMethod)
        if (m.isNotBlank()) {
            val hit = FoodDict.methodMark.find(m)?.value
            if (hit != null && methodNear(name, m, original)) return m.take(6)
        }
        return FoodDict.methodMark.find(name)?.value ?: ""
    }

    /** 做法词必须出现在这道菜名里，或紧挨着它在原句中的位置（前后几个字内），不能是句中别处的做法 */
    private fun methodNear(name: String, method: String, original: String): Boolean {
        if (name.contains(method)) return true
        var idx = original.indexOf(name)
        while (idx >= 0) {
            val start = maxOf(0, idx - 3)
            val end = minOf(original.length, idx + name.length + 2)
            if (original.substring(start, end).contains(method)) return true
            idx = original.indexOf(name, idx + 1)
        }
        return false
    }

    fun parseCat(raw: String): Cat? {
        val key = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z\\u4e00-\\u9fa5]"), "")
        return when (key) {
            "", "UNKNOWN", "OTHER", "NONE" -> null
            "GRAIN", "GRAINS", "STAPLE", "CARB", "CARBS", "RICE", "NOODLE", "主食", "主食谷薯", "谷薯", "谷物" -> Cat.GRAIN
            "VEG", "VEGETABLE", "VEGETABLES", "蔬菜", "蔬菜类" -> Cat.VEG
            "FRUIT", "FRUITS", "水果", "水果类" -> Cat.FRUIT
            "MEAT", "PROTEIN", "SEAFOOD", "FISH", "肉类", "鱼虾肉类", "鱼虾", "肉" -> Cat.MEAT
            "EGG", "EGGS", "蛋", "蛋类" -> Cat.EGG
            "DAIRY", "MILK", "奶", "奶类", "乳制品" -> Cat.DAIRY
            "SOY", "BEAN", "SOYBEAN", "豆制品", "豆类" -> Cat.SOY
            "NUTS", "NUT", "坚果", "坚果类" -> Cat.NUTS
            "DRINK", "DRINKS", "BEVERAGE", "BEVERAGES", "饮品", "饮料", "饮品饮料" -> Cat.DRINK
            "SNACK", "SNACKS", "DESSERT", "SWEET", "SWEETS", "零食", "零食甜点", "甜点", "零食类" -> Cat.SNACK
            else -> Cat.entries.firstOrNull { it.name == key }
        }
    }

    fun parseMeal(raw: String): Meal {
        val key = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z\\u4e00-\\u9fa5]"), "")
        return when (key) {
            "BREAKFAST", "早餐", "早饭", "早" -> Meal.BREAKFAST
            "LUNCH", "午餐", "午饭", "中餐", "午" -> Meal.LUNCH
            "DINNER", "SUPPER", "晚餐", "晚饭", "晚" -> Meal.DINNER
            "SNACK", "加餐", "下午茶", "夜宵", "宵夜", "点心" -> Meal.SNACK
            else -> Meal.UNKNOWN
        }
    }

    fun parseLevel(raw: String): Level {
        val key = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z\\u4e00-\\u9fa5]"), "")
        return when (key) {
            "FEW", "LOW", "LITTLE", "SMALL", "LIGHT", "少", "少量", "一点点", "较少" -> Level.FEW
            "MORE", "HIGH", "LARGE", "MANY", "HEAVY", "多", "较多", "很多", "大量" -> Level.MORE
            "NORMAL", "MEDIUM", "MODERATE", "适量", "正常", "一般" -> Level.NORMAL
            else -> Level.NORMAL
        }
    }

    /** 原文的份量词比模型自评的程度更可靠：两碗 → 较多，半杯 → 少量 */
    private fun levelFromQuantity(quantity: String): Level? {
        if (quantity.isBlank()) return null
        return when {
            FoodDict.qtyMore.containsMatchIn(quantity) -> Level.MORE
            FoodDict.qtyFew.containsMatchIn(quantity) -> Level.FEW
            else -> null
        }
    }

    /**
     * 用词库校准类别：
     * - 词名精确命中词库 → 以词库为准（如 烤串→肉、螺蛳粉→主食、牛肉面→主食）；
     * - 词名包含词库词，且模型类别在候选类别中 → 尊重模型（如 番茄牛腩：肉/蔬菜皆可，取模型）；
     * - 不然：有长度≥2 的词库线索时取最长命中（如 清炒菜心→菜心→蔬菜、炸蛋→蛋→蛋类）；
     *   只有单字线索时优先尊重模型的合法类别，避免“抹茶大福→茶→饮品”这类误伤。
     */
    private fun resolveCat(name: String, rawCat: String): Cat? {
        val modelCat = parseCat(rawCat)
        val exact = FoodDict.flat.firstOrNull { it.second == name }?.first
            ?: LocalParser.kb?.entries()?.firstOrNull { it.term == name }?.cat
        if (exact != null) return exact
        val hits = FoodDict.flat.filter { name.contains(it.second) }
        val kbHits = LocalParser.kb?.entries()?.filter { name.contains(it.term) } ?: emptyList()
        if (hits.isEmpty() && kbHits.isEmpty()) return modelCat
        val cats = (hits.map { it.first } + kbHits.map { it.cat }).distinct()
        if (modelCat != null && modelCat in cats) return modelCat
        if (hits.isNotEmpty()) return hits.first().first
        val best = kbHits.first()
        if (best.term.length >= 2) return best.cat
        return modelCat ?: best.cat
    }
}
