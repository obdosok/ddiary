package com.ddiary.ui.extension

import androidx.compose.runtime.Composable
import com.ddiary.ui.chart.ChartPoint

/**
 * Level B/F chart extension data with neutral Level A defaults: `lineStyle = null` means the canvas
 * uses `DdiaryTheme.dataColors.dataGlucose`, no background layer, and no header or extra-tile
 * content (docs/specs/0006-ui-core.md). `:app-full` fills the Level B/F slots; `:app-store` passes
 * the defaults.
 */
class ChartSlots(
    val lineStyle: ((ChartPoint) -> ChartLineStyle)? = null,
    val background: ChartBackgroundLayer? = null,
    val headerTrailing: (@Composable () -> Unit)? = null,
    val headerDelta: (@Composable () -> Unit)? = null,
    val headerMeta: (@Composable () -> Unit)? = null,
    val extraTiles: (@Composable () -> Unit)? = null,
) {
    /** Extras of the Home Insulin and Food tiles; set only through [withTiles] so the constructor stays small. */
    var tiles: HomeTileSlots = HomeTileSlots()
        private set

    fun withTiles(tiles: HomeTileSlots): ChartSlots =
        ChartSlots(lineStyle, background, headerTrailing, headerDelta, headerMeta, extraTiles).also {
            it.tiles = tiles
        }
}
