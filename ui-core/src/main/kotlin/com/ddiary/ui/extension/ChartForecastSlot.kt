package com.ddiary.ui.extension

import androidx.compose.runtime.Composable

/**
 * Level F forecast slot (docs/specs/ui/0016-forecast-overlay-and-what-if.md). A positive [extendMs]
 * reserves a pane right of "now" that continues the time axis by up to that long (capped to a
 * share of the plot); [layer] draws in it with the `ChartBackgroundLayer` contract, under the
 * recorded readings, and may be null. [caption] sits under the chart on Home and fullscreen,
 * [controls] only on fullscreen. `:app-store` passes none of it.
 */
class ChartForecastSlot(
    val layer: ChartBackgroundLayer? = null,
    val extendMs: Long = 0L,
    val caption: (@Composable () -> Unit)? = null,
    val controls: (@Composable () -> Unit)? = null,
)
