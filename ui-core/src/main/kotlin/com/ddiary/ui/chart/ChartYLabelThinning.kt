package com.ddiary.ui.chart

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

internal const val CHART_Y_LABEL_MIN_GAP_DP = 26

/**
 * Drops each y-axis label closer than [CHART_Y_LABEL_MIN_GAP_DP] to the previously kept one, lowest value up;
 * gridlines are drawn from the unthinned ticks (UI spec 0018, Height budget).
 */
internal fun thinYTickLabels(ticks: List<ChartAxes.YTick>, density: Density): List<ChartAxes.YTick> {
    val minGapPx = with(density) { CHART_Y_LABEL_MIN_GAP_DP.dp.toPx() }
    val kept = mutableListOf<ChartAxes.YTick>()
    for (tick in ticks.sortedBy { it.mgDl }) {
        if (kept.isEmpty() || kept.last().y - tick.y >= minGapPx) kept += tick
    }
    return kept
}
