package com.ddiary.ui.extension

import androidx.compose.runtime.Composable

/**
 * Level F forecast slot (docs/specs/ui/0016-forecast-overlay-and-what-if.md). A positive [extendMs]
 * is the chart's future headroom: the live window, the pan range and Now end that long after now
 * (UI spec 0006); [layer] draws on the plot's own time axis with the `ChartBackgroundLayer` contract,
 * under the recorded readings, and may be null. [caption] sits under the chart on Home and fullscreen,
 * [controls] only on fullscreen. [home] is the variant the Home card uses instead of this slot (the overlay is
 * always on there), and [iconRowControl] is the What-if control at the start of the Home icon row. `:app-store`
 * passes none of it.
 */
class ChartForecastSlot(
    val layer: ChartBackgroundLayer? = null,
    val extendMs: Long = 0L,
    val caption: (@Composable () -> Unit)? = null,
    val controls: (@Composable () -> Unit)? = null,
    val home: ChartForecastSlot? = null,
    val iconRowControl: (@Composable () -> Unit)? = null,
)
