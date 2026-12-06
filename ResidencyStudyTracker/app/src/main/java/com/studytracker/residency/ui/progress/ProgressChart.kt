package com.studytracker.residency.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private fun niceStep(raw: Double): Double {
    if (raw <= 0.0) return 1.0
    val exp = floor(log10(raw))
    val f = raw / 10.0.pow(exp)
    val nf = when {
        f <= 1.0 -> 1.0
        f <= 2.0 -> 2.0
        f <= 5.0 -> 5.0
        else -> 10.0
    }
    return nf * 10.0.pow(exp)
}

@Composable
fun ProgressChart(
    baseline: List<Double>,
    studied: List<Double>,
    mockDays: List<Int>,
    todayDay: Int,
    dayLabel: (Int) -> String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val n = baseline.size
    if (n < 2) {
        Text("Not enough plan days to draw a chart.", style = AppText.caption, color = colors.muted, modifier = modifier)
        return
    }
    val measurer = rememberTextMeasurer()
    var selected by remember(n) { mutableIntStateOf(0) }
    val studiedEnd = todayDay.coerceIn(0, studied.size)

    val readout = if (selected > 0) {
        val plan = formatFigure(baseline[selected - 1])
        val st = if (selected <= studiedEnd) formatFigure(studied[selected - 1]) else "-"
        "Day $selected \u00B7 ${dayLabel(selected)}: plan $plan, studied $st"
    } else "Touch the chart to see a day"

    val description = buildString {
        append("Progress chart. The plan reaches ${formatFigure(baseline.last())} pages on day $n. ")
        if (studiedEnd >= 1) append("Studied ${formatFigure(studied[studiedEnd - 1])} pages through day $studiedEnd. ")
        else append("Nothing studied yet. ")
        if (mockDays.isNotEmpty()) append("Mock days: ${mockDays.joinToString(", ")}. ")
        append(readout)
    }

    Column(modifier) {
        Text(readout, style = MaterialTheme.typography.bodyMedium)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics { contentDescription = description }
                .pointerInput(n) {
                    val leftPx = 44.dp.toPx()
                    val rightPx = 10.dp.toPx()
                    fun dayAt(x: Float): Int {
                        val w = (size.width - leftPx - rightPx).coerceAtLeast(1f)
                        return (((x - leftPx) / w) * (n - 1)).roundToInt().coerceIn(0, n - 1) + 1
                    }
                    detectTapGestures(onTap = { o ->
                        val d = dayAt(o.x)
                        selected = if (d == selected) 0 else d
                    })
                }
                .pointerInput(n) {
                    val leftPx = 44.dp.toPx()
                    val rightPx = 10.dp.toPx()
                    fun dayAt(x: Float): Int {
                        val w = (size.width - leftPx - rightPx).coerceAtLeast(1f)
                        return (((x - leftPx) / w) * (n - 1)).roundToInt().coerceIn(0, n - 1) + 1
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { o -> selected = dayAt(o.x) },
                        onHorizontalDrag = { change, _ ->
                            selected = dayAt(change.position.x)
                            change.consume()
                        }
                    )
                }
        ) {
            val left = 44.dp.toPx()
            val right = 10.dp.toPx()
            val top = 10.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val w = size.width - left - right
            val h = size.height - top - bottomPad
            if (w <= 0f || h <= 0f) return@Canvas

            val maxV = maxOf(baseline.max(), studied.take(studiedEnd).maxOrNull() ?: 0.0, 1.0)
            val step = niceStep(maxV / 4.0)
            val yMax = step * ceil(maxV / step)
            val labelStyle = TextStyle(fontSize = 11.sp, color = colors.muted)

            fun px(day: Int) = left + (day - 1).toFloat() / (n - 1) * w
            fun py(v: Double) = top + h - (v / yMax).toFloat() * h

            var t = 0.0
            while (t <= yMax + step * 0.01) {
                val y = py(t)
                drawLine(colors.outline, Offset(left, y), Offset(left + w, y), strokeWidth = 1.dp.toPx())
                val tl = measurer.measure(formatFigure(t), labelStyle)
                drawText(tl, topLeft = Offset(left - 6.dp.toPx() - tl.size.width, y - tl.size.height / 2f))
                t += step
            }

            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            for (d in mockDays) {
                if (d < 1 || d > n) continue
                drawLine(
                    colors.muted.copy(alpha = 0.7f), Offset(px(d), top), Offset(px(d), top + h),
                    strokeWidth = 1.dp.toPx(), pathEffect = dash
                )
            }

            val plan = Path()
            baseline.forEachIndexed { i, v ->
                if (i == 0) plan.moveTo(px(1), py(v)) else plan.lineTo(px(i + 1), py(v))
            }
            drawPath(plan, colors.muted, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))

            if (studiedEnd >= 1) {
                val line = Path()
                for (i in 0 until studiedEnd) {
                    if (i == 0) line.moveTo(px(1), py(studied[0])) else line.lineTo(px(i + 1), py(studied[i]))
                }
                drawPath(line, colors.text, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(colors.text, 4.dp.toPx(), Offset(px(studiedEnd), py(studied[studiedEnd - 1])))
            }

            val xs = listOf(1, (n + 1) / 2, n).distinct()
            for (d in xs) {
                val tl = measurer.measure(dayLabel(d), labelStyle)
                val x = when (d) {
                    1 -> px(d)
                    n -> px(d) - tl.size.width
                    else -> px(d) - tl.size.width / 2f
                }
                drawText(tl, topLeft = Offset(x, top + h + 6.dp.toPx()))
            }

            if (selected in 1..n) {
                val x = px(selected)
                drawLine(colors.text, Offset(x, top), Offset(x, top + h), strokeWidth = 1.dp.toPx())
                drawCircle(colors.muted, 4.dp.toPx(), Offset(x, py(baseline[selected - 1])))
                if (selected <= studiedEnd) {
                    drawCircle(colors.text, 5.dp.toPx(), Offset(x, py(studied[selected - 1])))
                }
            }
        }
        Text("Grey: plan. Black or white: studied. Dashed: mock days.", style = AppText.caption, color = colors.muted)
    }
}
