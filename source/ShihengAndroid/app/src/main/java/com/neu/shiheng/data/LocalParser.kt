package com.neu.shiheng.data

/** 本地规则解析引擎：在端侧模型不可用或加载失败时兜底，输出与模型一致的结构 */
object LocalParser {

    private var seq = 0
    private fun newId(prefix: String): String = "$prefix${System.currentTimeMillis()}_${seq++}"

    /** 可注入的知识库字典；为空时仅使用内置本地词库，离线单测可替换为内存字典 */
    var kb: KbDictionary? = null

    data class Seg(val meal: Meal, val text: String)

    /** 份量/做法归属的片段分隔符 */
    private const val SEG_BREAKS = "、，,；;和与及配加了的喝吃"

    fun splitByTime(text: String): List<Seg> {
        val marks = mutableListOf<Pair<Int, Meal>>()
        FoodDict.timeMarks.forEach { (meal, words) ->
            words.forEach { w ->
                var idx = text.indexOf(w)
                while (idx >= 0) {
                    marks.add(idx to meal)
                    idx = text.indexOf(w, idx + 1)
                }
            }
        }
        val sorted = marks.sortedBy { it.first }
        if (sorted.isEmpty()) return listOf(Seg(Meal.UNKNOWN, text))

        val segs = mutableListOf<Seg>()
        sorted.forEachIndexed { i, (pos, meal) ->
            val end = if (i + 1 < sorted.size) sorted[i + 1].first else text.length
            segs.add(Seg(meal, text.substring(pos, end)))
        }
        if (sorted.first().first > 0) {
            segs.add(0, Seg(Meal.UNKNOWN, text.substring(0, sorted.first().first)))
        }
        return segs
    }

    fun findFoods(segText: String, meal: Meal): List<FoodItem> {
        val foods = mutableListOf<FoodItem>()
        val used = mutableListOf<IntRange>()

        // 本地人工校验词库优先；知识库条目作为未命中时的兜底扩充
        scan(segText, meal, FoodDict.flat.map { (cat, word) ->
            Candidate(word, cat, "", "rule-dict")
        }, used, foods)
        kb?.entries()?.let { entries ->
            scan(segText, meal, entries.map { Candidate(it.term, it.cat, it.foodId, it.channel) }, used, foods)
        }
        return foods
    }

    private data class Candidate(val word: String, val cat: Cat, val foodId: String, val channel: String)

    private fun scan(
        segText: String,
        meal: Meal,
        candidates: List<Candidate>,
        used: MutableList<IntRange>,
        foods: MutableList<FoodItem>
    ) {
        candidates.forEach { (word, cat, foodId, channel) ->
            var pos = segText.indexOf(word)
            while (pos >= 0) {
                val covered = used.any { pos in it }
                if (!covered) {
                    // 份量与做法只在相邻片段里找：遇到“、，和配加”等分隔就截断，
                    // 避免把“两碗米饭”算到旁边的酸菜头上，或把“水煮蛋”的做法算给美式咖啡
                    val leftRaw = segText.substring(maxOf(0, pos - 4), pos)
                    val leftCut = leftRaw.indexOfLast { it in SEG_BREAKS }
                    val left = if (leftCut >= 0) leftRaw.substring(leftCut + 1) else leftRaw
                    val rightRaw = segText.substring(pos + word.length, minOf(segText.length, pos + word.length + 6))
                    val rightCut = rightRaw.indexOfFirst { it in SEG_BREAKS }
                    val right = if (rightCut >= 0) rightRaw.substring(0, rightCut) else rightRaw
                    val window = left + word + right

                    var level = Level.NORMAL
                    if (FoodDict.qtyMore.containsMatchIn(window)) level = Level.MORE
                    else if (FoodDict.qtyFew.containsMatchIn(window)) level = Level.FEW

                    val method = FoodDict.methodMark.findAll(left).lastOrNull()?.value ?: ""
                    val hasQty = FoodDict.qtyMark.containsMatchIn(window)
                    val confidence = if (hasQty) "high" else "medium"

                    foods.add(FoodItem(newId("f"), word, cat, meal, level, method, confidence, foodId, channel))
                    used.add(pos until pos + word.length)
                }
                pos = segText.indexOf(word, pos + 1)
            }
        }
    }

    fun findSensory(segText: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        FoodDict.sensoryDef.forEach { (key, def) ->
            for ((value, regex) in def.rules) {
                if (regex.containsMatchIn(segText)) {
                    out[key] = value
                    break
                }
            }
        }
        return out
    }

    fun parse(text: String): ParseResult {
        val foods = mutableListOf<FoodItem>()
        val sensory = mutableMapOf<String, String>()
        splitByTime(text).forEach { seg ->
            foods.addAll(findFoods(seg.text, seg.meal))
            findSensory(seg.text).forEach { (k, v) ->
                if (!sensory.containsKey(k)) sensory[k] = v
            }
        }
        return ParseResult(foods, sensory)
    }
}
