package com.ddiary.ui.full.analytics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AgpBin
import com.ddiary.insights.TargetRange
import com.ddiary.ui.format.GlucoseFormatter

internal const val OUTER_ALPHA = 0.18f
internal const val INNER_ALPHA = 0.38f
private const val LAST_BIN = 95
private const val AGP_MIN_MG_DL = 40.0
private const val BINS_PER_HOUR = 4
private const val HOUR_LABEL_STEP = 6
private const val DAY_HOURS = 24
private const val LABEL_HALF_WIDTH = 6f
private val LEFT_MARGIN = 34.dp
private val RIGHT_MARGIN = 4.dp
private val BOTTOM_MARGIN = 18.dp
private val TOP_MARGIN = 6.dp
private val MEDIAN_STROKE = 2.2.dp
private val TARGET_STROKE = 1.dp
private val DASH = 4.dp
private val SINGLE_BIN_RADIUS = 2.dp

internal class AgpStyle(val line: Color, val muted: Color, val label: TextStyle)

internal class AgpLabels(val range: TargetRange, val unit: DisplayUnit, val formatter: GlucoseFormatter)

/** The two shaded bands: the outer percentile pair and the quartiles. */
private enum class AgpBand(val alpha: Float, val lower: (AgpBin) -> Double, val upper: (AgpBin) -> Double) {
    OUTER(OUTER_ALPHA, { it.outerLow }, { it.outerHigh }),
    INNER(INNER_ALPHA, { it.quartileLow }, { it.quartileHigh }),
}

/** Maps a bin index and a glucose value to canvas coordinates; y runs from 40 mg/dL to [maxMgDl]. */
private class AgpScale(
    val left: Float,
    val top: Float,
    val plotWidth: Float,
    val plotHeight: Float,
    val maxMgDl: Double,
) {
    fun x(bin: Int): Float = left + plotWidth * bin / LAST_BIN

    fun y(mgDl: Double): Float =
        top + plotHeight * (1 - ((mgDl - AGP_MIN_MG_DL) / (maxMgDl - AGP_MIN_MG_DL))).toFloat()
}

/** Draws bands, median, dashed target bounds and the axes; every empty bin ends a run. */
internal fun DrawScope.drawAgp(bins: List<AgpBin?>, labels: AgpLabels, measurer: TextMeasurer, style: AgpStyle) {
    val left = LEFT_MARGIN.toPx()
    val top = TOP_MARGIN.toPx()
    val scale = AgpScale(
        left = left,
        top = top,
        plotWidth = size.width - left - RIGHT_MARGIN.toPx(),
        plotHeight = size.height - top - BOTTOM_MARGIN.toPx(),
        maxMgDl = agpTopMgDl(bins),
    )
    agpRuns(bins).forEach { run -> drawRun(bins, run, scale, style) }
    listOf(labels.range.low, labels.range.high).forEach { bound ->
        val lineY = scale.y(bound.mgDl)
        drawLine(
            style.muted,
            Offset(left, lineY),
            Offset(size.width, lineY),
            TARGET_STROKE.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH.toPx(), DASH.toPx())),
        )
        val text = labels.formatter.formatValue(bound, labels.unit)
        drawText(measurer, text, Offset(0f, lineY - LABEL_HALF_WIDTH * 2), style.label)
    }
    for (hour in 0..DAY_HOURS step HOUR_LABEL_STEP) {
        val labelX = (scale.x(hour * BINS_PER_HOUR) - LABEL_HALF_WIDTH).coerceAtMost(size.width - LABEL_HALF_WIDTH * 2)
        val labelY = size.height - BOTTOM_MARGIN.toPx()
        drawText(measurer, hour.toString().padStart(2, '0'), Offset(labelX, labelY), style.label)
    }
}

private fun DrawScope.drawRun(bins: List<AgpBin?>, run: IntRange, scale: AgpScale, style: AgpStyle) {
    if (run.count() == 1) {
        val median = requireNotNull(bins[run.first]).median
        drawCircle(style.line, SINGLE_BIN_RADIUS.toPx(), Offset(scale.x(run.first), scale.y(median)))
        return
    }
    AgpBand.entries.forEach { band -> drawBand(bins, run, scale, band, style.line.copy(alpha = band.alpha)) }
    val median = Path()
    run.forEachIndexed { index, bin ->
        val y = scale.y(requireNotNull(bins[bin]).median)
        if (index == 0) median.moveTo(scale.x(bin), y) else median.lineTo(scale.x(bin), y)
    }
    drawPath(median, style.line, style = Stroke(MEDIAN_STROKE.toPx()))
}

private fun DrawScope.drawBand(bins: List<AgpBin?>, run: IntRange, scale: AgpScale, band: AgpBand, color: Color) {
    val path = Path()
    run.forEachIndexed { index, bin ->
        val y = scale.y(band.upper(requireNotNull(bins[bin])))
        if (index == 0) path.moveTo(scale.x(bin), y) else path.lineTo(scale.x(bin), y)
    }
    run.reversed().forEach { bin -> path.lineTo(scale.x(bin), scale.y(band.lower(requireNotNull(bins[bin])))) }
    path.close()
    drawPath(path, color)
}
