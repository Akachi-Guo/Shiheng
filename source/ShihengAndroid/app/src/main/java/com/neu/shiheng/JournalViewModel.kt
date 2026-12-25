package com.neu.shiheng

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.neu.shiheng.data.AppState
import com.neu.shiheng.data.Cat
import com.neu.shiheng.data.Cup
import com.neu.shiheng.data.DayJournal
import com.neu.shiheng.data.Exporter
import com.neu.shiheng.data.FoodItem
import com.neu.shiheng.data.Habit
import com.neu.shiheng.data.KbDatabase
import com.neu.shiheng.data.Level
import com.neu.shiheng.data.LocalParser
import com.neu.shiheng.data.Meal
import com.neu.shiheng.data.Radar
import com.neu.shiheng.data.RawText
import com.neu.shiheng.data.Rules
import com.neu.shiheng.data.SeedData
import com.neu.shiheng.data.Store
import com.neu.shiheng.data.WaterEvent
import com.neu.shiheng.llm.LlmManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class JournalViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app
    var state: AppState = Store.load(app)
        private set
    val llm = LlmManager(app)

    init {
        KbDatabase.init(app)
        LocalParser.kb = KbDatabase
    }

    /** 递增版本号，驱动 Compose 重组 */
    var version by mutableIntStateOf(0); private set
    private fun bump() {
        version++
        Store.save(context)
    }

    var lastSource by mutableStateOf(""); private set

    /** 最近一次操作的用户提示（解析结果、空输入、导入结果等） */
    var lastNotice by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set

    private fun currentKey(): String = Store.todayKey()

    fun today(): DayJournal = state.journals.getOrPut(currentKey()) { DayJournal() }

    fun initLlm() = llm.init()

    /** 端侧小模型是否已就绪（决定记一餐时的等待文案与结果来源提示） */
    fun llmReady(): Boolean = llm.status.value == LlmManager.Status.READY

    /** 设置页导入端侧模型：拷入私有目录后后台加载，失败自动保持规则引擎 */
    var modelImporting by mutableStateOf(false); private set
    var modelMsg by mutableStateOf(""); private set

    fun importModel(uri: android.net.Uri) {
        if (modelImporting) return
        modelImporting = true
        modelMsg = "正在导入模型文件…"
        viewModelScope.launch {
            val ok = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { llm.installModel(it) }
                        ?: error("无法读取所选文件")
                }
            }.getOrNull() == true
            if (ok) {
                modelMsg = "模型已导入，正在后台加载（约需数十秒）…"
                llm.init()
            } else {
                modelMsg = "模型导入失败：请选择有效的 .litertlm 端侧模型文件（如 Qwen3-0.6B.litertlm，不超过 2GB）。"
            }
            modelImporting = false
        }
    }

    // ---------- 自然语言解析 ----------
    /** forcedMeal 非空时，把这一句里认出的食物都归到指定餐次；onDone 回调是否认出了食物 */
    fun parse(text: String, forcedMeal: Meal? = null, onDone: (Boolean) -> Unit = {}) {
        val input = text.trim().take(300)
        if (input.isBlank()) {
            lastNotice = "先写一句吃了什么吧。"
            onDone(false)
            return
        }
        if (busy) return
        busy = true
        lastNotice = ""
        viewModelScope.launch {
            var recognized = false
            try {
                val (result, source) = llm.analyze(input)
                val day = today()
                var added = 0
                result.foods.forEach { nf ->
                    val food = if (forcedMeal != null) nf.copy(meal = forcedMeal) else nf
                    if (day.foods.none { it.name == food.name && it.meal == food.meal }) {
                        day.foods.add(food)
                        added++
                    }
                }
                result.sensory.forEach { (k, v) ->
                    if (!day.sensory.containsKey(k)) day.sensory[k] = v
                }
                day.raw.add(RawText(input, nowText()))
                lastSource = source
                recognized = result.foods.isNotEmpty()
                val byModel = source == LlmManager.SOURCE_LLM
                lastNotice = when {
                    added > 0 -> "记下了 $added 样 · " + if (byModel) "小模型认的" else "词库认的"
                    recognized -> "这一餐已经记过啦"
                    else -> "没太认出来，可以手动加一条"
                }
            } catch (e: Exception) {
                lastNotice = "没认出来，稍后再试试或手动加一条。"
            } finally {
                busy = false
                bump()
                onDone(recognized)
            }
        }
    }

    fun clearNotice() {
        lastNotice = ""
    }

    // ---------- 条目校正（只改事实，不改分数） ----------
    fun updateFood(id: String, name: String, cat: Cat, method: String, meal: Meal, level: Level) {
        val cleanName = name.replace(Regex("[\\u0000-\\u001F\\u007F]"), "").trim().take(20)
        if (cleanName.isBlank()) return
        findFood(id)?.let {
            it.name = cleanName
            it.cat = cat
            it.method = method.trim().take(6)
            it.meal = meal
            it.level = level
            it.confidence = "high" // 用户亲自确认过的条目
            bump()
        }
    }

    fun updateLevel(id: String, level: Level) {
        findFood(id)?.let { it.level = level; it.confidence = "high"; bump() }
    }

    fun updateMeal(id: String, meal: Meal) {
        findFood(id)?.let { it.meal = meal; bump() }
    }

    fun deleteFood(id: String) {
        val day = today()
        day.foods.removeAll { it.id == id }
        bump()
    }

    fun addManual(name: String, cat: Cat, meal: Meal, level: Level, method: String = "") {
        val clean = name.replace(Regex("[\\u0000-\\u001F\\u007F]"), "").trim().take(20)
        if (clean.isBlank()) return
        today().foods.add(
            FoodItem(
                id = newId("f"),
                name = clean, cat = cat, meal = meal, level = level,
                method = method.trim().take(6), confidence = "high"
            )
        )
        bump()
    }

    fun setSensory(key: String, value: String?) {
        if (value == null) today().sensory.remove(key) else today().sensory[key] = value
        bump()
    }

    // ---------- 喝水 ----------
    fun addWater(cup: Cup) {
        today().waterEvents.add(WaterEvent(newId("w"), cup.ml, System.currentTimeMillis()))
        bump()
    }

    fun undoWater() {
        val day = today()
        if (day.waterEvents.isNotEmpty()) {
            day.waterEvents.removeAt(day.waterEvents.lastIndex)
            bump()
        }
    }

    // ---------- 习惯打卡（独立于营养雷达） ----------
    fun toggleHabitToday(id: String) {
        val dk = currentKey()
        val set = state.habitRecords.getOrPut(id) { mutableSetOf() }
        if (!set.remove(dk)) set.add(dk)
        bump()
    }

    fun isHabitDoneToday(id: String): Boolean = state.habitRecords[id]?.contains(currentKey()) == true

    // ---------- 设置 ----------
    fun setMode(mode: String) {
        state.mode = mode; bump()
    }

    fun setWaterGoal(goal: Int) {
        state.waterGoal = goal.coerceIn(300, 5000); bump()
    }

    fun addCup(name: String, ml: Int) {
        val clean = name.trim().take(12)
        if (clean.isBlank() || state.cups.size >= 10) return
        state.cups.add(Cup(newId("c"), clean, ml.coerceIn(10, 3000))); bump()
    }

    fun updateCup(id: String, name: String, ml: Int) {
        val clean = name.trim().take(12)
        if (clean.isBlank()) return
        state.cups.firstOrNull { it.id == id }?.let {
            it.name = clean; it.ml = ml.coerceIn(10, 3000); bump()
        }
    }

    fun removeCup(id: String) {
        if (state.cups.size > 1) {
            state.cups.removeAll { it.id == id }; bump()
        }
    }

    fun addHabit(name: String) {
        val clean = name.trim().take(20)
        if (clean.isBlank() || state.habits.size >= 20) return
        state.habits.add(Habit(newId("h"), clean)); bump()
    }

    fun removeHabit(id: String) {
        state.habits.removeAll { it.id == id }
        state.habitRecords.remove(id)
        bump()
    }

    // ---------- 数据管理 ----------
    fun clearAll() {
        state.journals.clear()
        state.habitRecords.clear()
        state.isSample = false
        lastNotice = "清空啦，从第一笔开始记吧。"
        bump()
    }

    fun loadSample() {
        val sample = SeedData.build()
        state.journals.clear()
        state.journals.putAll(sample.journals)
        state.habitRecords.clear()
        state.mode = sample.mode
        state.waterGoal = sample.waterGoal
        state.cups.clear(); state.cups.addAll(sample.cups)
        state.habits.clear(); state.habits.addAll(sample.habits)
        state.isSample = true
        lastNotice = "已载入 7 天示例数据。"
        bump()
    }

    fun exportJsonText(): String = Store.exportJson(state)

    fun exportCsvText(): String = Exporter.buildCsv(state)

    fun suggestedExportName(kind: String, ext: String): String = Exporter.exportFileName(kind, ext)

    /** 导入备份；失败时保留当前数据并返回错误原因 */
    fun importJsonText(text: String): Result<Unit> = Store.importJson(text).map { imported ->
        state = imported
        Store.replace(imported)
        lastNotice = "已从备份恢复：${imported.journals.size} 天记录。"
        bump()
    }

    // ---------- 计算属性 ----------
    fun radar(): Radar.Result = Radar.calc(today(), state.waterGoal)

    fun ruleHits(days: Int = 7): List<Rules.Hit> = Rules.run(state, days)

    fun validDayCount(days: Int): Int = Rules.aggregate(state, days).validDays.size

    fun todayWater(): Int = Store.dayWater(state, currentKey()) ?: 0

    fun avgMetrics(days: Int = 7): List<Pair<String, Float?>> {
        val sums = mutableMapOf<String, Float>()
        val counts = mutableMapOf<String, Int>()
        Store.lastNDays(days).forEach { dk ->
            val j = state.journals[dk] ?: return@forEach
            val r = Radar.calc(j, state.waterGoal)
            Radar.axes.forEach { (k) ->
                r.scores[k]?.let { v ->
                    sums[k] = (sums[k] ?: 0f) + v
                    counts[k] = (counts[k] ?: 0) + 1
                }
            }
        }
        return Radar.axes.map { (k, label) ->
            label to (counts[k]?.let { sums[k]!! / it })
        }
    }

    fun waterSeries(days: Int = 7): List<Pair<String, Int?>> =
        Store.lastNDays(days).map { it to Store.dayWater(state, it) }

    /** 近 N 天里有记录的日子，新的在前；用于往期账本按天按餐翻看 */
    fun recordDays(days: Int): List<Pair<String, DayJournal>> =
        Store.lastNDays(days).asReversed().mapNotNull { dk ->
            val j = state.journals[dk]
            if (j != null && (j.foods.isNotEmpty() || j.waterEvents.isNotEmpty())) dk to j else null
        }

    private fun findFood(id: String): FoodItem? = today().foods.firstOrNull { it.id == id }

    private fun nowText(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    private fun newId(prefix: String): String = prefix + UUID.randomUUID().toString().take(8)

    override fun onCleared() {
        super.onCleared()
        llm.close()
    }
}
