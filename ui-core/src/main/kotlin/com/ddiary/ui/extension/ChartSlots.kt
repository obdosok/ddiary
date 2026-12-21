package com.ddiary.ui.extension

import androidx.compose.runtime.Composable
import com.ddiary.ui.chart.ChartPoint

/**
 * Level B/F chart extension data with neutral Level A defaults: `lineStyle = null` means the canvas
 * uses `DdiaryTheme.dataColors.dataGlucose`, no background layer, and no header, extra-tile
 * or forecast content (docs/specs/0006-ui-core.md). `:app-full` fills the Level B/F slots; `:app-store` passes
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
    /** Level F forecast content; null (the default) leaves Level A rendering untouched. */
    var forecast: ChartForecastSlot? = null
        private set

    /** Extras of the Home Insulin and Food tiles; empty by default, so Level A tiles stay unchanged. */
    var tiles: HomeTileSlots = HomeTileSlots()
        private set

    fun withForecast(slot: ChartForecastSlot?): ChartSlots = copy(forecast = slot, tiles = tiles)

    fun withTiles(tiles: HomeTileSlots): ChartSlots = copy(forecast = forecast, tiles = tiles)

    /** The slots the Home chart card draws: the forecast slot's Home variant when it has one. */
    fun forHome(): ChartSlots = forecast?.home?.let { withForecast(it) } ?: this

    // The two late-bound slots stay out of the constructor (detekt's parameter limit); every copy carries both.
    private fun copy(forecast: ChartForecastSlot?, tiles: HomeTileSlots): ChartSlots =
        ChartSlots(lineStyle, background, headerTrailing, headerDelta, headerMeta, extraTiles).also {
            it.forecast = forecast
            it.tiles = tiles
        }
}
