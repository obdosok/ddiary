package com.ddiary.ui.extension

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.ddiary.ui.chart.ChartPoint

private val DEFAULT_LINE_COLOR = Color(0xFF2B3036)
private val DEFAULT_LINE_STYLE: (ChartPoint) -> ChartLineStyle = { ChartLineStyle(DEFAULT_LINE_COLOR) }

/**
 * Level B/F chart extension data with neutral Level A defaults: one neutral line colour, no
 * background layer, and no header or extra-tile content (docs/specs/0006-ui-core.md). `:app-full`
 * fills the Level B/F slots; `:app-store` passes the defaults.
 */
class ChartSlots(
    val lineStyle: (ChartPoint) -> ChartLineStyle = DEFAULT_LINE_STYLE,
    val background: ChartBackgroundLayer? = null,
    val headerTrailing: (@Composable () -> Unit)? = null,
    val extraTiles: (@Composable () -> Unit)? = null,
)
