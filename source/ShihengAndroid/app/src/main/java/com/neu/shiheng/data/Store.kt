package com.neu.shiheng.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 本地持久化：全部写入应用内部文件，不联网、无第三方库 */
object Store {
    private const val FILE_NAME = "shiheng_state.json"
    const val SCHEMA_VERSION = "1.1"
    const val RULE_VERSION = "SH-RULES-2026.12"
    const val MODEL_VERSION = "Qwen3-0.6B / LiteRT-LM 0.19.1"

    private const val MAX_JOURNALS = 3660
    private const val MAX_FOODS_PER_DAY = 200
    private const val MAX_RAW_PER_DAY = 50
    private const val MAX_WATER_PER_DAY = 200
    private const val MAX_CUPS = 30
    private const val MAX_HABITS = 50
    private const val MAX_NAME_LEN = 40

    private val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val validModes = setOf("balance", "weight", "glucose", "light")

    private var cached: AppState? = null

    fun load(context: Context): AppState {
        cached?.let { return it }
        val file = File(context.filesDir, FILE_NAME)
        val state = if (file.exists()) {
            runCatching { parseState(JSONObject(file.readText(Charsets.UTF_8))) }
                .getOrElse {
                    // 数据文件损坏：不静默塞入演示数据，改用空白账本，保留损坏文件副本
                    runCatching { file.copyTo(File(context.filesDir, "shiheng_state.corrupt.json"), overwrite = true) }
                    SeedData.empty()
                }
        } else {
            // 首次启动给空白账本：示例数据改为在「我的 → 示例数据」主动载入
            SeedData.empty()
        }
        cached = state
        return state
    }

    fun save(context: Context) {
        val state = cached ?: return
        val file = File(context.filesDir, FILE_NAME)
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")
        tmp.writeText(serialize(state).toString(2), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun replace(state: AppState) {
        cached = state
    }

    // ---------- 日期工具 ----------
    fun key(date: Date): String {
        val c = Calendar.getInstance().apply { time = date }
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun todayKey(): String = key(Date())

    fun lastNDays(n: Int): List<String> {
        val list = mutableListOf<String>()
        val c = Calendar.getInstance()
        for (i in n - 1 downTo 0) {
            val d = c.clone() as Calendar
            d.add(Calendar.DAY_OF_MONTH, -i)
            list.add(key(d.time))
        }
        return list
    }

    fun dayWater(state: AppState, dk: String): Int? {
        val day = state.journals[dk] ?: return null
        if (day.waterEvents.isEmpty()) return null
        return day.waterEvents.sumOf { it.ml }
    }

    // ---------- 导出 / 导入 ----------
    /** 带版本信息的完整导出（JSON 字符串） */
    fun exportJson(state: AppState): String {
        val time = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())
        return JSONObject().apply {
            put("schema_version", SCHEMA_VERSION)
            put("app", "食衡")
            put("export_time", time)
            put("rule_version", RULE_VERSION)
            put("model_version", MODEL_VERSION)
            put("data", serialize(state))
        }.toString(2)
    }

    /** 从导出文件恢复；格式不合法时返回 failure，不覆盖当前数据 */
    fun importJson(text: String): Result<AppState> = runCatching {
        require(text.length <= 2_000_000) { "文件过大" }
        val root = JSONObject(text)
        val data = root.optJSONObject("data") ?: root
        require(data.has("journals") || data.has("cups") || data.has("mode")) { "不是食衡的备份文件" }
        parseState(data)
    }

    // ---------- 序列化 ----------
    private fun serialize(state: AppState): JSONObject = JSONObject().apply {
        put("mode", state.mode)
        put("waterGoal", state.waterGoal)
        put("isSample", state.isSample)
        put("cups", JSONArray().apply {
            state.cups.forEach { c ->
                put(JSONObject().put("id", c.id).put("name", c.name).put("ml", c.ml))
            }
        })
        put("habits", JSONArray().apply {
            state.habits.forEach { h ->
                put(JSONObject().put("id", h.id).put("name", h.name))
            }
        })
        put("habitRecords", JSONObject().apply {
            state.habitRecords.forEach { (hid, days) ->
                put(hid, JSONArray().apply { days.sorted().forEach { put(it) } })
            }
        })
        put("journals", JSONObject().apply {
            state.journals.forEach { (dk, day) -> put(dk, serializeDay(day)) }
        })
    }

    private fun serializeDay(day: DayJournal): JSONObject = JSONObject().apply {
        put("raw", JSONArray().apply {
            day.raw.forEach { r ->
                put(JSONObject().put("text", r.text).put("time", r.time))
            }
        })
        put("foods", JSONArray().apply {
            day.foods.forEach { f ->
                put(
                    JSONObject()
                        .put("id", f.id).put("name", f.name).put("cat", f.cat.name)
                        .put("meal", f.meal.name).put("level", f.level.label)
                        .put("method", f.method).put("confidence", f.confidence)
                        .put("foodId", f.foodId).put("channel", f.channel)
                )
            }
        })
        put("sensory", JSONObject().apply {
            day.sensory.forEach { (k, v) -> put(k, v) }
        })
        put("waterEvents", JSONArray().apply {
            day.waterEvents.forEach { w ->
                put(JSONObject().put("id", w.id).put("ml", w.ml).put("time", w.time))
            }
        })
    }

    // ---------- 反序列化（带边界校验，防坏数据/异常导入撑爆界面） ----------
    private fun parseState(obj: JSONObject): AppState {
        val cups = mutableListOf<Cup>()
        obj.optJSONArray("cups")?.let { arr ->
            val n = minOf(arr.length(), MAX_CUPS)
            for (i in 0 until n) {
                val o = arr.optJSONObject(i) ?: continue
                val name = sanitize(o.optString("name"), 12).ifBlank { "杯子" }
                cups.add(Cup(sanitize(o.optString("id"), 40).ifBlank { "c$i" }, name, o.optInt("ml", 250).coerceIn(10, 3000)))
            }
        }
        if (cups.isEmpty()) cups.addAll(SeedData.defaultCups())

        val habits = mutableListOf<Habit>()
        obj.optJSONArray("habits")?.let { arr ->
            val n = minOf(arr.length(), MAX_HABITS)
            for (i in 0 until n) {
                val o = arr.optJSONObject(i) ?: continue
                val name = sanitize(o.optString("name"), 20)
                if (name.isNotBlank()) {
                    habits.add(Habit(sanitize(o.optString("id"), 40).ifBlank { "h$i" }, name))
                }
            }
        }

        val journals = mutableMapOf<String, DayJournal>()
        obj.optJSONObject("journals")?.let { j ->
            val keys = j.keys()
            while (keys.hasNext() && journals.size < MAX_JOURNALS) {
                val dk = keys.next()
                if (!dateRegex.matches(dk)) continue
                val dayObj = j.optJSONObject(dk) ?: continue
                journals[dk] = parseDay(dayObj)
            }
        }

        val habitRecords = mutableMapOf<String, MutableSet<String>>()
        obj.optJSONObject("habitRecords")?.let { hr ->
            val keys = hr.keys()
            var count = 0
            while (keys.hasNext() && count < MAX_HABITS) {
                val hid = keys.next()
                val arr = hr.optJSONArray(hid) ?: continue
                val set = mutableSetOf<String>()
                for (i in 0 until minOf(arr.length(), 3660)) {
                    val d = arr.optString(i)
                    if (dateRegex.matches(d)) set.add(d)
                }
                if (set.isNotEmpty()) habitRecords[sanitize(hid, 40)] = set
                count++
            }
        }

        val mode = obj.optString("mode", "balance").let { if (it in validModes) it else "balance" }
        return AppState(
            mode = mode,
            waterGoal = obj.optInt("waterGoal", 1500).coerceIn(300, 5000),
            cups = cups,
            habits = habits,
            habitRecords = habitRecords,
            journals = journals,
            isSample = obj.optBoolean("isSample", false)
        )
    }

    private fun parseDay(obj: JSONObject): DayJournal {
        val raw = mutableListOf<RawText>()
        obj.optJSONArray("raw")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_RAW_PER_DAY)) {
                val o = arr.optJSONObject(i) ?: continue
                val t = sanitize(o.optString("text"), 500)
                if (t.isNotBlank()) raw.add(RawText(t, sanitize(o.optString("time"), 8).take(8)))
            }
        }
        val foods = mutableListOf<FoodItem>()
        obj.optJSONArray("foods")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_FOODS_PER_DAY)) {
                val o = arr.optJSONObject(i) ?: continue
                val name = sanitize(o.optString("name"), MAX_NAME_LEN)
                if (name.isBlank()) continue
                foods.add(
                    FoodItem(
                        id = sanitize(o.optString("id"), 40).ifBlank { "f$i" },
                        name = name,
                        cat = Cat.fromName(o.optString("cat")) ?: Cat.VEG,
                        meal = Meal.fromName(o.optString("meal")),
                        level = Level.fromLabel(o.optString("level")),
                        method = sanitize(o.optString("method"), 12),
                        confidence = o.optString("confidence", "medium").let {
                            if (it == "high" || it == "medium" || it == "low") it else "medium"
                        },
                        foodId = sanitize(o.optString("foodId"), 40),
                        channel = sanitize(o.optString("channel"), 20)
                    )
                )
            }
        }
        val sensory = mutableMapOf<String, String>()
        obj.optJSONObject("sensory")?.let { s ->
            val keys = s.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val def = FoodDict.sensoryDef[k] ?: continue
                val v = s.optString(k)
                if (v in def.options) sensory[k] = v
            }
        }
        val water = mutableListOf<WaterEvent>()
        obj.optJSONArray("waterEvents")?.let { arr ->
            for (i in 0 until minOf(arr.length(), MAX_WATER_PER_DAY)) {
                val o = arr.optJSONObject(i) ?: continue
                water.add(
                    WaterEvent(
                        sanitize(o.optString("id"), 40).ifBlank { "w$i" },
                        o.optInt("ml", 250).coerceIn(10, 3000),
                        o.optLong("time", 0L)
                    )
                )
            }
        }
        return DayJournal(raw, foods, sensory, water)
    }

    private fun sanitize(s: String, maxLen: Int): String =
        s.replace(Regex("[\\u0000-\\u001F\\u007F]"), "").trim().take(maxLen)
}
