package com.example.mediscanai.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.mediscanai.domain.model.TrendPoint
import com.example.mediscanai.domain.model.formatValue
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Vertical extent of the plot: all values plus the latest lab range, with some headroom. */
internal fun trendBounds(points: List<TrendPoint>): Pair<Double, Double> {
    val range = points.last().range
    val all = points.map { it.value } + listOfNotNull(range?.low, range?.high)
    val min = all.min()
    val max = all.max()
    val pad = ((max - min) * 0.12).takeIf { it > 0 } ?: (abs(max) * 0.1).coerceAtLeast(1.0)
    return (min - pad).let { if (min >= 0) it.coerceAtLeast(0.0) else it } to max + pad
}

/**
 * One parameter over time. The shaded band is the range from the most recent report. Touch or drag
 * to read a point; the same numbers are listed as text below the chart by the caller.
 */
@Composable
fun TrendChart(points: List<TrendPoint>, modifier: Modifier = Modifier) {
    require(points.size >= 2)
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val line = colors.primary
    val surface = colors.surfaceContainerLow
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val axisDate = remember { DateTimeFormatter.ofPattern("d MMM yy") }

    val start = points.first().date.toEpochDay()
    val span = points.last().date.toEpochDay() - start
    // Several reports on one day share an x position in time, so spread those by order instead.
    val fraction = { i: Int ->
        if (span == 0L) i.toFloat() / points.lastIndex else (points[i].date.toEpochDay() - start).toFloat() / span
    }
    val (min, max) = trendBounds(points)
    val range = points.last().range
    val point = points[selected]

    Column(modifier) {
        Text(
            "${point.value.formatValue()} ${point.unit}".trim() + " · ${point.status.label} · ${point.date.display()}",
            style = MaterialTheme.typography.titleSmall,
        )
        Canvas(
            Modifier.fillMaxWidth().height(200.dp)
                .semantics {
                    contentDescription = "Trend of ${points.size} results from ${points.first().value.formatValue()} " +
                        "on ${points.first().date.display()} to ${points.last().value.formatValue()} on ${points.last().date.display()}"
                }
                .pointerInput(points) {
                    val left = 44.dp.toPx()
                    val right = 12.dp.toPx()
                    fun pick(x: Float) {
                        val f = (x - left) / (size.width - left - right)
                        selected = points.indices.minBy { abs(fraction(it) - f) }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        pick(down.position.x)
                        horizontalDrag(down.id) { pick(it.position.x); it.consume() }
                    }
                },
        ) {
            val left = 44.dp.toPx()
            val top = 12.dp.toPx()
            val width = size.width - left - 12.dp.toPx()
            val height = size.height - top - 24.dp.toPx()
            fun y(v: Double) = top + height * (1 - ((v - min) / (max - min))).toFloat()
            fun at(i: Int) = Offset(left + width * fraction(i), y(points[i].value))

            if (range != null) {
                val bandTop = range.high?.let(::y) ?: top
                val bandBottom = range.low?.let(::y) ?: (top + height)
                drawRect(colors.secondary.copy(alpha = 0.14f), Offset(left, bandTop), Size(width, bandBottom - bandTop))
                drawText(measurer, "Latest lab range", Offset(left + 6.dp.toPx(), bandTop + 2.dp.toPx()), labelStyle)
            }
            listOf(min, (min + max) / 2, max).forEach { v ->
                drawLine(colors.outlineVariant, Offset(left, y(v)), Offset(left + width, y(v)), 1.dp.toPx())
                val text = measurer.measure("%.${if (max - min < 10) 1 else 0}f".format(java.util.Locale.ROOT, v), labelStyle)
                drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y(v) - text.size.height / 2))
            }
            val first = measurer.measure(points.first().date.format(axisDate), labelStyle)
            val last = measurer.measure(points.last().date.format(axisDate), labelStyle)
            drawText(first, topLeft = Offset(left, top + height + 6.dp.toPx()))
            if (span > 0) drawText(last, topLeft = Offset(left + width - last.size.width, top + height + 6.dp.toPx()))

            drawLine(colors.outline, Offset(at(selected).x, top), Offset(at(selected).x, top + height), 1.dp.toPx())
            val path = Path().apply {
                points.indices.forEach { i -> at(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.indices.forEach { i ->
                val radius = if (i == selected) 6.dp.toPx() else 4.dp.toPx()
                drawCircle(surface, radius + 2.dp.toPx(), at(i))
                drawCircle(line, radius, at(i))
            }
        }
    }
}
