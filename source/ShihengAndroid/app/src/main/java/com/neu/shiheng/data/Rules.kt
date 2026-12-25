package com.neu.shiheng.data

/** 窗口化规则引擎：基于近 N 天真实记录生成建议，每条建议可追溯触发依据 */
object Rules {

    /** 覆盖门槛：进入趋势分析所需的最少有效记录天数（产品可用性参数，非医学标准） */
    fun threshold(days: Int): Int = when (days) {
        7 -> 4
        14 -> 8
        30 -> 17
        else -> maxOf(4, (days * 0.55).toInt() + 1)
    }

    data class Aggregate(
        val validDays: List<String>,
        val catDays: Map<Cat, List<String>>,
        val waterLow: List<String>
    )

    data class Hit(
        val ruleId: String,
        val priority: Int,
        val title: String,
        val body: String,
        val trace: Map<String, String>
    )

    fun aggregate(state: AppState, days: Int = 7): Aggregate {
        val window = Store.lastNDays(days)
        val valid = window.filter { dk ->
            val j = state.journals[dk]
            j != null && (j.foods.isNotEmpty() || j.waterEvents.isNotEmpty())
        }
        val catDays = Cat.entries.associateWith { c ->
            valid.filter { dk -> state.journals[dk]!!.foods.any { it.cat == c } }
        }
        val waterLow = valid.filter { dk ->
            val w = Store.dayWater(state, dk)
            w != null && w < state.waterGoal * 0.7
        }
        return Aggregate(valid, catDays, waterLow)
    }

    fun run(state: AppState, days: Int = 7): List<Hit> {
        val a = aggregate(state, days)
        val out = mutableListOf<Hit>()
        val mode = state.mode
        val need = threshold(days)
        val enough = a.validDays.size >= need

        if (!enough) {
            out.add(
                Hit(
                    "R-COVERAGE-01", 1, "再多记几天，看得更准",
                    "近 $days 天记了 ${a.validDays.size} 天，等有 $need 天再帮你看结构。",
                    mapOf(
                        "有效记录日" to "${a.validDays.size} 天",
                        "覆盖门槛" to "$need 天",
                        "依据" to "有效日不足，只做信息不足提示；未记录日不视为未摄入"
                    )
                )
            )
        }

        if (mode in listOf("balance", "weight") && enough) {
            val fd = a.catDays[Cat.FRUIT].orEmpty()
            if (fd.size.toFloat() / a.validDays.size < 0.4f) {
                out.add(
                               Hit(
                    "R-FRUIT-01", 3, "水果出现得有点少",
                    "这些天水果不多，下一餐加一份完整水果试试。",
                    mapOf(
                        "有效记录日" to "${a.validDays.size} 天",
                        "有水果" to "${fd.size} 天",
                        "依据" to "水果记录占比低于 40%，果汁不等同水果"
                    )
                )
                )
            }
        }

        if (mode in listOf("balance", "glucose", "light") && enough) {
            val vd = a.catDays[Cat.VEG].orEmpty()
            if (vd.size.toFloat() / a.validDays.size < 0.5f) {
                out.add(
                               Hit(
                    "R-VEG-01", 3, "蔬菜可以再多一点",
                    "蔬菜出现得不算多，下一餐多夹一筷子就好。",
                    mapOf(
                        "有效记录日" to "${a.validDays.size} 天",
                        "有蔬菜" to "${vd.size} 天",
                        "依据" to "蔬菜记录占比低于 50%"
                    )
                )
                )
            }
        }

        if (mode in listOf("balance", "weight", "glucose")) {
            val n = a.validDays.sumOf { dk ->
                state.journals[dk]!!.foods.count { it.cat == Cat.DRINK && it.name.contains("奶茶") }
            }
            val drinkThreshold = when (days) {
                7 -> 3
                14 -> 5
                else -> 8
            }
            if (n >= drinkThreshold) {
                out.add(
                               Hit(
                    "R-SWEET-01", 2, "含糖饮品有点频繁",
                    "近 $days 天奶茶之类出现了 $n 次，下次换杯白水或无糖的试试。",
                    mapOf(
                        "含糖饮品" to "$n 次",
                        "依据" to "跨天计数达到 $drinkThreshold 次，不推算糖克数"
                    )
                )
                )
            }
        }

        if (enough && a.waterLow.size >= 3) {
            out.add(
                           Hit(
                "R-WATER-01", 2, "白水喝得有点少",
                "不少天白水都低于目标，想起来就喝几口。",
                mapOf(
                    "低水日" to "${a.waterLow.size} 天",
                    "依据" to "低水日达到 3 天触发"
                )
            )
            )
        }

        if (enough) {
            val g = a.catDays[Cat.GRAIN].orEmpty()
            val v = a.catDays[Cat.VEG].orEmpty()
            if (g.size >= need && v.size >= need) {
                out.add(
                               Hit(
                    "R-GOOD-01", 4, "主食蔬菜搭配挺稳",
                    "主食和蔬菜都有好好记，照这个节奏来。",
                    mapOf(
                        "主食" to "${g.size} 天",
                        "蔬菜" to "${v.size} 天",
                        "依据" to "有效日达到 $need 天且主食蔬菜稳定"
                    )
                )
                )
            }
        }

        return out.sortedBy { it.priority }
    }
}
