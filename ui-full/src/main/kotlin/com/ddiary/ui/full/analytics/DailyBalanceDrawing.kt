package com.ddiary.ui.full.analytics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

private val DOT_RADIUS = 2.dp
private val MEDIAN_STROKE = 2.5.dp
private val GRID_STROKE = 1.dp
private val LABEL_GAP = 6.dp
private val BAR_GAP = 0.5.dp
private const val DOT_ALPHA = 0.5f

internal class BalanceColors(
    val series: Color,
    val grid: Color,
    val label: Color,
    val bolus: Color,
    val basal: Color,
) {
    val dot: Color get() = series.copy(alpha = DOT_ALPHA)
}

/** One axis as drawn: its range and the measured labels of its ticks. */
internal class DrawnAxis(val axis: BalanceAxis, val labels: List<TextLayoutResult>)

/** The x position of day [index] of [count], shared by both charts; [left] leaves room for the y labels. */
private fun DrawScope.dayX(index: Int, count: Int, left: Float): Float =
    left + (size.width - left) / count * (index + index + 1) / 2

/** The plot of a y axis inside the canvas; values above the top sit at the top edge. */
private class Plot(val top: Float, val height: Float, val max: Double) {
    fun y(value: Double): Float = top + height * (1 - (value / max).coerceIn(0.0, 1.0)).toFloat()
}

private fun DrawScope.drawGrid(plot: Plot, drawn: DrawnAxis, left: Float, color: Color) {
    drawn.axis.ticks.zip(drawn.labels).forEach { (tick, label) ->
        val y = plot.y(tick)
        drawLine(color, Offset(left, y), Offset(size.width, y), GRID_STROKE.toPx())
        val x = (left - LABEL_GAP.toPx() - label.size.width).coerceAtLeast(0f)
        drawText(label, topLeft = Offset(x, y - label.size.height / 2f))
    }
}

/** The dots of the days, the median line, broken where it is missing, and the month labels under them. */
internal fun DrawScope.drawIsf(
    values: List<Pair<Double?, Double?>>,
    months: List<Pair<Int, TextLayoutResult>>,
    drawn: DrawnAxis,
    left: Float,
    colors: BalanceColors,
) {
    val top = drawn.labels.first().size.height / 2f
    val bottom = drawn.labels.first().size.height + LABEL_GAP.toPx()
    val plot = Plot(top, size.height - top - bottom, drawn.axis.top)
    drawGrid(plot, drawn, left, colors.grid)
    months.forEach { (index, label) ->
        val x = dayX(index, values.size, left)
        drawLine(colors.grid, Offset(x, top), Offset(x, top + plot.height), GRID_STROKE.toPx())
        val labelX = (x - label.size.width / 2f).coerceIn(left, size.width - label.size.width)
        drawText(label, topLeft = Offset(labelX, size.height - label.size.height))
    }
    values.forEachIndexed { index, (day, _) ->
        if (day != null) {
            drawCircle(colors.dot, DOT_RADIUS.toPx(), Offset(dayX(index, values.size, left), plot.y(day)))
        }
    }
    val line = Path()
    var broken = true
    values.forEachIndexed { index, (_, median) ->
        if (median != null) {
            val x = dayX(index, values.size, left)
            val y = plot.y(median)
            val alone = broken && values.getOrNull(index + 1)?.second == null
            if (alone) drawCircle(colors.series, MEDIAN_STROKE.toPx() / 2, Offset(x, y))
            if (broken) line.moveTo(x, y) else line.lineTo(x, y)
        }
        broken = median == null
    }
    drawPath(line, colors.series, style = Stroke(MEDIAN_STROKE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** One bar per day, basal at the bottom and bolus on top. */
internal fun DrawScope.drawInsulin(
    days: List<DailyBalancePoint>,
    drawn: DrawnAxis,
    left: Float,
    colors: BalanceColors,
) {
    val half = drawn.labels.first().size.height / 2f
    val plot = Plot(half, size.height - half * 2, drawn.axis.top)
    drawGrid(plot, drawn, left, colors.grid)
    val width = ((size.width - left) / days.size - BAR_GAP.toPx()).coerceAtLeast(1f)
    days.forEachIndexed { index, day ->
        val x = dayX(index, days.size, left) - width / 2
        val basalTop = plot.y(day.basalUnits)
        val bolusTop = plot.y(day.basalUnits + day.bolusUnits)
        drawRect(colors.basal, Offset(x, basalTop), Size(width, plot.y(0.0) - basalTop))
        drawRect(colors.bolus, Offset(x, bolusTop), Size(width, basalTop - bolusTop))
    }
}
