package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

private const val HOUR_LINE_ALPHA = 0.35f
private const val MIDNIGHT_LINE_ALPHA = 0.55f
private const val X_LABEL_GAP_DP = 2

/** Hour lines are fainter than the value gridlines in both themes: the same colour at a lower alpha (UI spec 0006). */
internal fun chartHourLineColor(gridColor: Color): Color = gridColor.copy(alpha = gridColor.alpha * HOUR_LINE_ALPHA)

/** The midnight line is stronger than the hour lines but still fainter than the value gridlines. */
internal fun chartMidnightLineColor(gridColor: Color): Color =
    gridColor.copy(alpha = gridColor.alpha * MIDNIGHT_LINE_ALPHA)

/**
 * Keeps the X labels that fit: one that would cross the plot edge or come within [gapPx] of the
 * previously kept label is left out, while its line stays (UI spec 0006, T10.82).
 */
internal fun thinXTickLabels(
    ticks: List<ChartAxes.XTick>,
    widthOf: (ChartAxes.XTick) -> Float,
    plotWidth: Float,
    gapPx: Float,
): List<ChartAxes.XTick> {
    val kept = mutableListOf<ChartAxes.XTick>()
    var lastRight = Float.NEGATIVE_INFINITY
    for (tick in ticks.sortedBy { it.x }) {
        val width = widthOf(tick)
        val left = tick.x - width / 2f
        val right = left + width
        if (left < 0f || right > plotWidth || left < lastRight + gapPx) continue
        kept += tick
        lastRight = right
    }
    return kept
}

/** Draws the time or date labels under the plot, leaving out those that do not fit; the scope is at the plot origin. */
internal fun DrawScope.drawChartXLabels(geometry: ChartGeometry, gutters: ChartGutters, labels: ChartCanvasLabels) {
    val gap = X_LABEL_GAP_DP.dp.toPx()
    val ticks = geometry.axes.xTicks
    val layouts = ticks.associateWith { labels.textMeasurer.measure(text = it.label, style = labels.style) }
    val shown = thinXTickLabels(
        ticks = ticks,
        widthOf = { layouts.getValue(it).size.width.toFloat() },
        plotWidth = geometry.size.width,
        gapPx = gap,
    )
    for (tick in shown) {
        val layout = layouts.getValue(tick)
        val top = geometry.size.height + gutters.band + gutters.sleep + gap
        drawText(layout, topLeft = Offset(tick.x - layout.size.width / 2f, top))
    }
}
