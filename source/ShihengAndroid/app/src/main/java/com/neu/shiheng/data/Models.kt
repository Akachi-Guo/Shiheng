package com.neu.shiheng.data

/** 食物类别 */
enum class Cat(val label: String) {
    GRAIN("主食谷薯"),
    VEG("蔬菜"),
    FRUIT("水果"),
    MEAT("鱼虾肉类"),
    EGG("蛋类"),
    DAIRY("奶类"),
    SOY("豆制品"),
    NUTS("坚果"),
    DRINK("饮品"),
    SNACK("零食甜点");

    companion object {
        fun fromName(s: String): Cat? = entries.firstOrNull { it.name == s }
    }
}

/** 餐次 */
enum class Meal(val label: String) {
    BREAKFAST("早餐"),
    LUNCH("午餐"),
    DINNER("晚餐"),
    SNACK("加餐"),
    UNKNOWN("未注明");

    companion object {
        fun fromName(s: String): Meal = entries.firstOrNull { it.name == s } ?: UNKNOWN
    }
}

/** 摄入程度 */
enum class Level(val label: String) {
    FEW("少量"),
    NORMAL("适量"),
    MORE("较多");

    companion object {
        fun fromLabel(s: String): Level = entries.firstOrNull { it.label == s } ?: NORMAL
    }
}

/** 单个结构化食物条目 */
data class FoodItem(
    val id: String,
    var name: String,
    var cat: Cat,
    var meal: Meal,
    var level: Level,
    var method: String,
    var confidence: String, // high / medium / low
    /** 知识库条目 ID（未命中本地知识库时为空串），用于结论回溯 */
    var foodId: String = "",
    /** 命中通道：rule-dict 本地词库 / kb-name 知识库规范名 / kb-alias 知识库别名 */
    var channel: String = ""
)

/** 饮水事件 */
data class WaterEvent(val id: String, val ml: Int, val time: Long)

/** 原始描述 */
data class RawText(val text: String, val time: String)

/** 一天的账本 */
data class DayJournal(
    val raw: MutableList<RawText> = mutableListOf(),
    val foods: MutableList<FoodItem> = mutableListOf(),
    val sensory: MutableMap<String, String> = mutableMapOf(),
    val waterEvents: MutableList<WaterEvent> = mutableListOf()
)

/** 杯具 */
data class Cup(val id: String, var name: String, var ml: Int)

/** 个人习惯 */
data class Habit(val id: String, val name: String)

/** 应用整体状态 */
data class AppState(
    var mode: String = "balance",
    var waterGoal: Int = 1500,
    var cups: MutableList<Cup> = mutableListOf(),
    var habits: MutableList<Habit> = mutableListOf(),
    /** 习惯打卡：习惯 ID → 已打卡日期集合（YYYY-MM-DD） */
    var habitRecords: MutableMap<String, MutableSet<String>> = mutableMapOf(),
    var journals: MutableMap<String, DayJournal> = mutableMapOf(),
    var isSample: Boolean = false
)

/** 模型解析后的中间结果 */
data class ParseResult(
    val foods: MutableList<FoodItem> = mutableListOf(),
    val sensory: Map<String, String> = emptyMap()
)
