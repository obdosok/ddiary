package com.ddiary.ui.chart

/** Activity of the loaded chart range; the band is absent when it is [isEmpty]. */
data class ChartActivityData(
    val samples: List<ChartActivitySample> = emptyList(),
    val sessions: List<ChartActivitySession> = emptyList(),
) {
    val isEmpty: Boolean get() = samples.isEmpty() && sessions.isEmpty()
}
