package com.neu.shiheng.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** 七维膳食画像计算：0–5 级，数据不足返回 null（待确认），用户不可直接改分 */
object Radar {

    val axes: List<Pair<String, String>> = listOf(
        "diversity" to "食物多样性",
        "vegfruit" to "蔬菜水果",
        "grain" to "主食结构",
        "protein" to "蛋白质来源",
        "dairysoy" to "奶豆坚果",
        "oilsalt" to "油盐糖与烹饪",
        "drink" to "饮水与饮品"
    )

    data class Result(val scores: Map<String, Int?>, val confidence: String)

    private fun clamp(v: Int, low: Int, high: Int) = max(low, min(high, v))

    fun calc(day: DayJournal, waterGoal: Int): Result {
        val foods = day.foods
        val sensory = day.sensory

        if (foods.isEmpty()) {
            return Result(axes.associate { it.first to null }, "low")
        }

        val catsHit = foods.map { it.cat }.toSet()
        val names = foods.map { it.name }.toSet()
        val levelWeight = mapOf(Level.FEW to 1, Level.NORMAL to 2, Level.MORE to 3)

        fun sumCat(cat: Cat): Int =
            foods.filter { it.cat == cat }.sumOf { levelWeight[it.level] ?: 2 }

        val scores = mutableMapOf<String, Int?>()

        var diversity = clamp(round(names.size * 5f / 8f).toInt(), 0, 5)
        if (catsHit.size >= 6) diversity = max(diversity, 4)
        scores["diversity"] = diversity

        scores["vegfruit"] = clamp(
            round((sumCat(Cat.VEG) + sumCat(Cat.FRUIT)) * 5f / 4f).toInt(), 0, 5
        )
        scores["grain"] = clamp(round(sumCat(Cat.GRAIN) * 5f / 3f).toInt(), 0, 5)

        scores["protein"] = clamp(
            foods.filter { it.cat in listOf(Cat.MEAT, Cat.EGG, Cat.SOY, Cat.DAIRY) }
                .map { it.cat }.toSet().size, 0, 5
        )
        scores["dairysoy"] = clamp(
            foods.filter { it.cat in listOf(Cat.DAIRY, Cat.SOY, Cat.NUTS) }
                .map { it.cat }.toSet().size, 0, 5
        )

        var oil = 5
        if (foods.any { it.method.contains("炸") || it.method.contains("煎") }) oil -= 2
        when (sensory["oily"]) {
            "很油" -> oil -= 2
            "油腻" -> oil -= 1
        }
        when (sensory["salty"]) {
            "很咸" -> oil -= 2
            "偏咸" -> oil -= 1
        }
        if (foods.any { it.cat == Cat.DRINK && it.name.contains("奶茶") }) oil -= 1
        scores["oilsalt"] = clamp(oil, 0, 5)

        val water = day.waterEvents.sumOf { it.ml }
        scores["drink"] = if (water > 0) {
            clamp(round(water * 5f / waterGoal).toInt(), 0, 5)
        } else null

        val mediumCount = foods.count { it.confidence == "medium" }
        val confidence = when {
            mediumCount.toFloat() / foods.size > 0.5f -> "low"
            mediumCount > 0 -> "mid"
            else -> "high"
        }
        return Result(scores, confidence)
    }
}
