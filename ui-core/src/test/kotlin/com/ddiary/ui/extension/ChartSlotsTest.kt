package com.ddiary.ui.extension

import androidx.compose.ui.graphics.Color
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertSame

class ChartSlotsTest {
    @Test
    fun defaultLevelAEmptySlotsAreNull() {
        val slots = ChartSlots()

        assertNull(slots.lineStyle)
        assertNull(slots.background)
        assertNull(slots.headerTrailing)
        assertNull(slots.headerMeta)
        assertNull(slots.extraTiles)
        assertNull(slots.tiles.insulinLine)
        assertNull(slots.tiles.insulinOnClick)
        assertNull(slots.tiles.insulinOverlay)
        assertNull(slots.tiles.foodLine)
    }

    @Test
    fun aProvidedLineStyleAppliesToEachPoint() {
        val slots = ChartSlots(lineStyle = { ChartLineStyle(Color.Red) })

        assertEquals(ChartLineStyle(Color.Red), slots.lineStyle?.invoke(point(100.0)))
    }

    @Test
    fun forecastThenTilesKeepsBoth() {
        val forecast = ChartForecastSlot(extendMs = 1L)
        val tiles = HomeTileSlots(insulinLine = HomeTileLine("IOB 1.0", "IOB 1.0"))

        val slots = ChartSlots(extraTiles = {}).withForecast(forecast).withTiles(tiles)

        assertSame(forecast, slots.forecast)
        assertSame(tiles, slots.tiles)
        assertNotNull(slots.extraTiles)
    }

    @Test
    fun tilesThenForecastKeepsBoth() {
        val forecast = ChartForecastSlot(extendMs = 1L)
        val tiles = HomeTileSlots(insulinLine = HomeTileLine("IOB 1.0", "IOB 1.0"))

        val slots = ChartSlots(extraTiles = {}).withTiles(tiles).withForecast(forecast)

        assertSame(forecast, slots.forecast)
        assertSame(tiles, slots.tiles)
        assertNotNull(slots.extraTiles)
    }

    @Test
    fun forHomeAfterWithTilesKeepsTheTilesAndTakesTheHomeForecast() {
        val home = ChartForecastSlot(extendMs = 2L)
        val tiles = HomeTileSlots(insulinLine = HomeTileLine("IOB 1.0", "IOB 1.0"))

        val slots = ChartSlots().withForecast(ChartForecastSlot(extendMs = 1L, home = home)).withTiles(tiles).forHome()

        assertSame(home, slots.forecast)
        assertSame(tiles, slots.tiles)
    }

    private fun point(mgDl: Double): ChartPoint = ChartPoint(
        utcMs = 1_000L,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        strand = "libre_ble",
    )
}
