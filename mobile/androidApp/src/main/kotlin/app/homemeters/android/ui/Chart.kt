package app.homemeters.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ChartSeries(val label: String, val values: List<Double>, val color: Color, val forecast: List<Boolean>? = null)
data class ChartLine(val label: String, val values: List<Double>)

/**
 * Bar chart on Canvas: stacked when [stacked], forecast bars outlined, optional dashed line.
 */
@Composable
fun BarChart(
    labels: List<String>,
    series: List<ChartSeries>,
    line: ChartLine?,
    stacked: Boolean,
    ink: Color,
    barColor: Color,
) {
    if (labels.isEmpty() || series.isEmpty()) return
    val n = labels.size
    val maxY = run {
        val stackedMax = if (stacked) {
            labels.indices.maxOf { i -> series.sumOf { it.values[i] } }
        } else {
            series.maxOf { s -> s.values.maxOrNull() ?: 0.0 }
        }
        maxOf(stackedMax, line?.values?.maxOrNull() ?: 0.0, 1.0)
    }
    val chartHeight = 200.dp
    val labelHeight = 18.dp

    // Bars grow from the baseline each time the data changes.
    val reduced = rememberReducedMotion()
    val grow = remember(labels, series) { Animatable(0f) }
    LaunchedEffect(labels, series) {
        grow.animateTo(1f, tween(durationMillis = motionMs(reduced, 800), easing = AppEase))
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(chartHeight + labelHeight),
    ) {
        val g = grow.value
        val chartH = size.height - labelHeight.toPx()
        val leftPad = 8.dp.toPx()
        val plotW = size.width - leftPad
        val groupW = plotW / n
        val barW = minOf(groupW * 0.62f, 46.dp.toPx())
        val gridColor = if (ink == Color.White || ink == Color(0xFFF2F2F2)) Color(0x38FFFFFF) else Color(0x2E000000)

        // horizontal grid + y labels (3 lines)
        repeat(4) { i ->
            val y = chartH * i / 3f
            drawLine(gridColor, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        labels.indices.forEach { i ->
            val cx = leftPad + groupW * i + groupW / 2
            val x0 = cx - barW / 2
            if (stacked) {
                var yTop = chartH
                series.forEach { s ->
                    val v = s.values[i]
                    if (v > 0) {
                        val h = (v / maxY * chartH).toFloat() * g
                        drawRoundRect(
                            color = s.color,
                            topLeft = Offset(x0, yTop - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                        yTop -= h
                    }
                }
            } else {
                val v = series.first().values[i]
                val fc = series.first().forecast?.get(i) ?: false
                val h = (v / maxY * chartH).toFloat() * g
                if (fc) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x0, chartH - h),
                        size = Size(barW, h),
                        style = Stroke(width = 2.5.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                } else {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x0, chartH - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }
            }
            // x labels: at most every ceil(n/6)
            val step = Math.ceil(n / 6.0).toInt().coerceAtLeast(1)
            if (i == n - 1 || (i % step == 0 && n - 1 - i >= step)) {
                drawContext.canvas.nativeCanvas.apply {
                    val paint = android.graphics.Paint().apply {
                        color = ink.toArgbCompat()
                        textSize = 11.sp.toPx()
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    drawText(labels[i], cx, chartH + 14.dp.toPx(), paint)
                }
            }
        }

        // dashed average line
        if (line != null) {
            val y = chartH - (line.values[0] / maxY * chartH).toFloat()
            var x = leftPad
            val dash = 6.dp.toPx()
            val gap = 5.dp.toPx()
            while (x < size.width) {
                drawLine(ink, Offset(x, y), Offset(minOf(x + dash, size.width), y), strokeWidth = 2.dp.toPx())
                x += dash + gap
            }
        }
    }

    if (series.size > 1 || line != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            series.forEach { s ->
                Row(
                    Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.size(12.dp).background(s.color, androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                    Text("  ${s.label}", color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (line != null) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(14.dp).height(2.dp).background(ink))
                    Text("  ${line.label}", color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun Color.toArgbCompat(): Int {
    val a = (alpha * 255).toInt()
    val r = (red * 255).toInt()
    val g = (green * 255).toInt()
    val b = (blue * 255).toInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
