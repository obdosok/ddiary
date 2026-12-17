package com.ddiary.ui.chart

/** Callbacks of the chart range bar: chips and the optional icon buttons (UI spec 0006). */
data class ChartRangeBarActions(
    val onSpanSelected: (ChartSpan) -> Unit,
    val onNow: (() -> Unit)? = null,
    val onJumpToDate: (() -> Unit)? = null,
    val onFullscreen: (() -> Unit)? = null,
)
