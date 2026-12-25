package com.neu.shiheng.data

import java.util.Locale

/** 本地数据导出：CSV（表格查看）与带版本号的 JSON 由 Store.exportJson 生成 */
object Exporter {

    /** 导出全部账本为 CSV（含 BOM，Excel 直接打开不乱码） */
    fun buildCsv(state: AppState): String {
        val sb = StringBuilder("\uFEFF")
        sb.append("日期,餐次,食物名称,类别,摄入程度,烹饪方式,可信度,油腻感,甜味感,咸味感,整体口味,辛辣感,当日饮水(毫升)\n")
        state.journals.toSortedMap().forEach { (dk, day) ->
            val s = day.sensory
            val water = if (day.waterEvents.isEmpty()) "" else day.waterEvents.sumOf { it.ml }.toString()
            val sensoryCols = listOf("oily", "sweet", "salty", "taste", "spicy").joinToString(",") { k ->
                csv(s[k] ?: "")
            }
            if (day.foods.isEmpty()) {
                if (day.waterEvents.isNotEmpty() || s.isNotEmpty()) {
                    sb.append(csv(dk)).append(",").append(csv("")).append(",").append(csv("")).append(",")
                        .append(csv("")).append(",").append(csv("")).append(",").append(csv("")).append(",")
                        .append(csv("")).append(",").append(sensoryCols).append(",").append(csv(water)).append("\n")
                }
            } else {
                day.foods.forEach { f ->
                    sb.append(csv(dk)).append(",")
                        .append(csv(f.meal.label)).append(",")
                        .append(csv(f.name)).append(",")
                        .append(csv(f.cat.label)).append(",")
                        .append(csv(f.level.label)).append(",")
                        .append(csv(f.method)).append(",")
                        .append(csv(confidenceLabel(f.confidence))).append(",")
                        .append(sensoryCols).append(",")
                        .append(csv(water)).append("\n")
                }
            }
        }
        return sb.toString()
    }

    private fun confidenceLabel(c: String): String = when (c) {
        "high" -> "高"
        "medium" -> "中"
        else -> "低"
    }

    private fun csv(v: String): String {
        val clean = v.replace(Regex("[\\r\\n]+"), " ")
        // 防止 Excel 公式注入：以 = + - @ 开头的文本前加单引号
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@')) "'$clean" else clean
        return if (safe.contains(',') || safe.contains('"')) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else safe
    }

    fun exportFileName(prefix: String, ext: String): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(java.util.Date())
        return "shiheng_${prefix}_$stamp.$ext"
    }
}
