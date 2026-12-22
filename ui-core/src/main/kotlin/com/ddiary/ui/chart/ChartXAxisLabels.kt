package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color

private const val HOUR_LINE_ALPHA = 0.35f
private const val MIDNIGHT_LINE_ALPHA = 0.55f

/** Hour lines are fainter than the value gridlines in both themes: the same colour at a lower alpha (UI spec 0006). */
internal fun chartHourLineColor(gridColor: Color): Color = gridColor.copy(alpha = gridColor.alpha * HOUR_LINE_ALPHA)

/** The midnight line is stronger than the hour lines but still fainter than the value gridlines. */
internal fun chartMidnightLineColor(gridColor: Color): Color = gridColor.copy(alpha = gridColor.alpha * MIDNIGHT_LINE_ALPHA)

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
