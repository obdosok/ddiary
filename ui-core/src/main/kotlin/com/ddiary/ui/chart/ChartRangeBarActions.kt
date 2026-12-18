package com.ddiary.ui.chart

/**
 * Callbacks of the chart range bar: the span chips (shown only when [onSpanSelected] is set, so
 * Home has none) and the optional icon buttons (UI spec 0006).
 */
data class ChartRangeBarActions(
    val onSpanSelected: ((ChartSpan) -> Unit)? = null,
    val onNow: (() -> Unit)? = null,
    val onJumpToDate: (() -> Unit)? = null,
    val onFullscreen: (() -> Unit)? = null,
)
