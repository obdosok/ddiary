package com.ddiary.ui.chart

import androidx.compose.runtime.Composable

/**
 * Callbacks of the chart range bar: the span chips (shown only when [onSpanSelected] is set, so
 * Home has none) and the optional icon buttons (UI spec 0006). [leading] is an optional control at
 * the start of the row (the Level F What-if control, UI spec 0016); null leaves the row unchanged.
 */
data class ChartRangeBarActions(
    val onSpanSelected: ((ChartSpan) -> Unit)? = null,
    val onNow: (() -> Unit)? = null,
    val onJumpToDate: (() -> Unit)? = null,
    val onFullscreen: (() -> Unit)? = null,
    val leading: (@Composable () -> Unit)? = null,
)
