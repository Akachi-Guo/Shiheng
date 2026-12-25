@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.neu.shiheng.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neu.shiheng.JournalViewModel
import com.neu.shiheng.data.DayJournal
import com.neu.shiheng.data.Meal
import com.neu.shiheng.data.Rules
import com.neu.shiheng.data.Store
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ReportScreen(vm: JournalViewModel) {
    vm.version
    var days by remember { mutableStateOf(7) }
    var expandedRule by remember { mutableStateOf<String?>(null) }
    val validDays = vm.validDayCount(days)
    val need = Rules.threshold(days)
    val enough = validDays >= need

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 26.dp)
    ) {
        Text(
            "看看最近的自己。",
            color = Color(0xFF2F4234),
            fontFamily = Serif,
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text("趋势比某一天的表现更值得关注。", color = Sub, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "近 7 天", 14 to "近 14 天", 30 to "近 30 天").forEach { (d, label) ->
                ChoiceChip(label, selected = days == d, onClick = { days = d; expandedRule = null })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (enough) "近 $days 天记了 $validDays 天，可以看看趋势了。"
            else "近 $days 天记了 $validDays 天，再多记几天会更准。",
            color = if (enough) MainDeep else Warn,
            fontSize = 11.sp
        )

        Spacer(Modifier.height(14.dp))

        AppCard {
            CardTitle("白水记录", "近 $days 天，没记的日期先留空")
            Spacer(Modifier.height(10.dp))
            WaterChart(vm, days)
        }

        Spacer(Modifier.height(14.dp))

        AppCard {
            CardTitle("膳食结构", "近 $days 天的平均表现，0–5 级")
            Spacer(Modifier.height(8.dp))
            vm.avgMetrics(days).forEach { (label, avg) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = Color(0xFF556452), fontSize = 12.sp, modifier = Modifier.width(88.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xFFEFF1EA))
                    ) {
                        if (avg != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth((avg / 5f).coerceIn(0f, 1f))
                                    .height(7.dp)
                                    .background(Color(0xFF91AA88))
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (avg != null) String.format(Locale.CHINA, "%.1f", avg) else "—",
                        color = if (avg != null) Color(0xFF4C6A52) else Faint,
                        fontSize = 11.sp,
                        fontWeight = if (avg != null) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(28.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 近期建议
        val hits = vm.ruleHits(days).take(3)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(InsightBg)
                .border(1.dp, InsightLine, RoundedCornerShape(20.dp))
                .padding(16.dp)
        ) {
            Text("🌿 最近可以留意的小事", color = InsightLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(4.dp))
            Text("挑一件顺手的试试就好", color = InsightInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (hits.isEmpty()) {
                Text("暂时没有特别要提醒的，照常吃就好。", color = InsightSub, fontSize = 12.sp)
            } else {
                hits.forEachIndexed { idx, h ->
                    if (idx > 0) Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.55f))
                            .clickable { expandedRule = if (expandedRule == h.ruleId) null else h.ruleId }
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(h.title, color = InsightInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                if (expandedRule == h.ruleId) "收起" else "看看依据",
                                color = InsightLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(h.body, color = InsightSub, fontSize = 12.sp, lineHeight = 18.sp)
                        if (expandedRule == h.ruleId) {
                            Spacer(Modifier.height(6.dp))
                            h.trace.forEach { (k, v) ->
                                Text("$k：$v", color = InsightLabel, fontSize = 10.sp, lineHeight = 16.sp)
                            }
                            Text("规则 ${h.ruleId}", color = InsightLabel.copy(alpha = 0.7f), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 往期账本：按天展开，每一餐都可查
        AppCard {
            CardTitle("往期账本", "点开一天，能看到那天每一餐记了什么")
            Spacer(Modifier.height(10.dp))
            val records = vm.recordDays(days)
            if (records.isEmpty()) {
                Text("这几天还没有记录，今天写一笔试试。", color = Faint, fontSize = 12.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    records.forEach { (dk, j) -> DayRecordRow(dk, j) }
                }
            }
        }
    }
}

@Composable
private fun DayRecordRow(dateKey: String, day: DayJournal) {
    var open by remember(dateKey) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WarmRow)
            .border(1.dp, Color(0xFFEEF0E9), shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(dayTitle(dateKey), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    dayDigest(day),
                    color = Color(0xFF909B8E),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(if (open) "收起" else "展开", color = MainDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                val meals = (MealSlots + Meal.UNKNOWN).filter { m -> day.foods.any { it.meal == m } }
                meals.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                        Text(
                            "${MealEmoji[m] ?: ""} ${m.label}",
                            color = Sub,
                            fontSize = 11.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.width(58.dp)
                        )
                        FlowRow(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            day.foods.filter { it.meal == m }.forEach { f ->
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFFF2F4EE))
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text("${f.name}·${f.level.label}", color = Color(0xFF55685A), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
                if (day.sensory.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("口感：${day.sensory.values.joinToString("、")}", color = Faint, fontSize = 10.sp)
                }
                val water = day.waterEvents.sumOf { it.ml }
                if (water > 0) {
                    Spacer(Modifier.height(3.dp))
                    Text("白水：$water ml", color = Faint, fontSize = 10.sp)
                }
            }
        }
    }
}

private fun dayDigest(day: DayJournal): String {
    val parts = mutableListOf<String>()
    MealSlots.forEach { m ->
        val n = day.foods.count { it.meal == m }
        if (n > 0) parts.add("${m.label.take(1)} $n")
    }
    val unknown = day.foods.count { it.meal == Meal.UNKNOWN }
    if (unknown > 0) parts.add("其他 $unknown")
    val water = day.waterEvents.sumOf { it.ml }
    if (water > 0) parts.add("水 $water ml")
    return if (parts.isEmpty()) "还没有记录" else parts.joinToString(" · ")
}

private val weekNames = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

private fun parseDay(dk: String): Calendar? {
    val d = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dk) }.getOrNull() ?: return null
    return Calendar.getInstance().apply { time = d }
}

private fun dateWithWeek(dk: String): String {
    val cal = parseDay(dk) ?: return dk
    val week = weekNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
    return "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 $week"
}

private fun dayTitle(dk: String): String {
    val today = Store.todayKey()
    val yesterday = Store.lastNDays(2).first()
    return when (dk) {
        today -> "今天 · ${dateWithWeek(dk)}"
        yesterday -> "昨天 · ${dateWithWeek(dk)}"
        else -> dateWithWeek(dk)
    }
}

private fun shortDay(dk: String, isLast: Boolean, days: Int): String {
    val cal = parseDay(dk) ?: return dk.takeLast(5)
    return if (days <= 7) {
        if (isLast) "今天" else weekNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
    } else {
        "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)}"
    }
}

@Composable
private fun WaterChart(vm: JournalViewModel, days: Int) {
    vm.version
    val series = vm.waterSeries(days)
    val goal = vm.state.waterGoal
    val recorded = series.mapNotNull { it.second }
    val maxMl = maxOf(2000, goal, ((recorded.maxOrNull() ?: 0) + 499) / 500 * 500).toFloat()
    val step = when {
        days <= 7 -> 1
        days <= 14 -> 2
        else -> 5
    }

    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(178.dp)
        ) {
            val w = size.width
            val h = size.height
            val left = 34.dp.toPx()
            val right = 8.dp.toPx()
            val top = 14.dp.toPx()
            val bottom = h - 8.dp.toPx()
            val chartW = w - left - right
            val chartH = bottom - top

            fun xAt(i: Int): Float =
                if (series.size == 1) left + chartW / 2 else left + chartW * i / (series.size - 1)

            fun yAt(ml: Int): Float = bottom - (ml / maxMl).coerceIn(0f, 1f) * chartH

            val paint = android.graphics.Paint().apply {
                color = android.graphics.Color.parseColor("#A0A99C")
                textSize = 9.sp.toPx()
                isAntiAlias = true
            }

            // 网格与刻度
            listOf(0f, 0.5f, 1f).forEach { f ->
                val y = bottom - chartH * f
                drawLine(Line, Offset(left, y), Offset(w - right, y), strokeWidth = 1.dp.toPx())
                drawIntoCanvas { c ->
                    paint.textAlign = android.graphics.Paint.Align.RIGHT
                    c.nativeCanvas.drawText("${(maxMl * f).toInt()}", left - 5.dp.toPx(), y + 3.dp.toPx(), paint)
                }
            }

            // 目标虚线
            val goalY = bottom - (goal / maxMl).coerceIn(0f, 1f) * chartH
            drawLine(
                Color(0xFFB9CDBF),
                Offset(left, goalY),
                Offset(w - right, goalY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f)
            )

            // 折线与面积：只连有记录的点
            val pts = series.mapIndexedNotNull { i, (_, ml) -> ml?.let { Offset(xAt(i), yAt(it)) } }
            if (pts.isNotEmpty()) {
                val line = Path()
                pts.forEachIndexed { i, p ->
                    if (i == 0) {
                        line.moveTo(p.x, p.y)
                    } else {
                        val prev = pts[i - 1]
                        val midX = (prev.x + p.x) / 2
                        line.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                    }
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(pts.last().x, bottom)
                    lineTo(pts.first().x, bottom)
                    close()
                }
                drawPath(
                    area,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF9DB9AD).copy(alpha = 0.40f), Color(0xFF9DB9AD).copy(alpha = 0.02f)),
                        startY = top,
                        endY = bottom
                    )
                )
                drawPath(
                    line,
                    color = Color(0xFF719A8B),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                pts.forEach { p ->
                    drawCircle(Card, radius = 4.dp.toPx(), center = p)
                    drawCircle(Color(0xFF719A8B), radius = 4.dp.toPx(), center = p, style = Stroke(2.dp.toPx()))
                }
            }

            // 目标文字
            drawIntoCanvas { c ->
                paint.textAlign = android.graphics.Paint.Align.LEFT
                paint.color = android.graphics.Color.parseColor("#8FA89A")
                val ty = if (goalY - 4.dp.toPx() < top) goalY + 11.dp.toPx() else goalY - 4.dp.toPx()
                c.nativeCanvas.drawText("目标 $goal", left + 4.dp.toPx(), ty, paint)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().padding(start = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            series.forEachIndexed { i, (dk, ml) ->
                val show = (i % step == 0) || i == series.lastIndex
                Text(
                    if (!show) "" else shortDay(dk, i == series.lastIndex, days),
                    color = if (ml == null) Faint else Sub,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("没有记录的日期不补 0，也不会拉低平均。", color = Faint, fontSize = 10.sp)
    }
}
