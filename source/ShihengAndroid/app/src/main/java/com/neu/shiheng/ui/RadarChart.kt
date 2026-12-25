package com.neu.shiheng.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neu.shiheng.data.Radar
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 图上的短标签，完整名称在下方列表里 */
private val shortLabels = listOf("多样性", "蔬果", "主食", "蛋白质", "奶豆坚果", "油盐糖", "饮水")

/** 七维雷达图：0–5 级，null 维度跳过并在图例标注“待确认” */
@Composable
fun RadarChart(
    scores: Map<String, Int?>,
    modifier: Modifier = Modifier
) {
    val n = Radar.axes.size
    val density = LocalDensity.current
    val textPaint = remember {
        Paint().apply {
            color = android.graphics.Color.parseColor("#7B8679")
            textSize = with(density) { 11.sp.toPx() }
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1.08f)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val cx = w / 2
        val cy = h / 2
        val labelGap = with(density) { 20.dp.toPx() }
        val r = min(w, h) / 2 - labelGap

        fun angle(i: Int) = -Math.PI / 2 + i * 2 * Math.PI / n
        fun point(i: Int, rr: Float): Offset {
            val a = angle(i)
            return Offset(cx + cos(a).toFloat() * rr, cy + sin(a).toFloat() * rr)
        }

        Canvas(Modifier.fillMaxSize()) {
            for (layer in 1..5) {
                val p = Path()
                for (i in 0 until n) {
                    val o = point(i, r * layer / 5)
                    if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
                }
                p.close()
                drawPath(p, color = Line, style = Stroke(width = 1f))
            }
            for (i in 0 until n) {
                drawLine(Line, Offset(cx, cy), point(i, r), strokeWidth = 1f)
            }

            val dataPath = Path()
            var started = false
            for (i in 0 until n) {
                val v = scores[Radar.axes[i].first] ?: continue
                val o = point(i, r * v / 5)
                if (!started) {
                    dataPath.moveTo(o.x, o.y); started = true
                } else {
                    dataPath.lineTo(o.x, o.y)
                }
            }
            if (started) {
                dataPath.close()
                drawPath(dataPath, color = Main.copy(alpha = 0.16f))
                drawPath(dataPath, color = Main, style = Stroke(width = 2.5f))
            }
            for (i in 0 until n) {
                val v = scores[Radar.axes[i].first] ?: continue
                drawCircle(Main, radius = 5f, center = point(i, r * v / 5))
            }

            drawIntoCanvas { canvas ->
                for (i in 0 until n) {
                    val o = point(i, r + labelGap * 0.85f)
                    canvas.nativeCanvas.drawText(shortLabels.getOrElse(i) { Radar.axes[i].second }, o.x, o.y, textPaint)
                }
            }
        }
    }
}
