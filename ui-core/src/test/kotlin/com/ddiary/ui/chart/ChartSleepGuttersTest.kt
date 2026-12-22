package com.ddiary.ui.chart

import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertEquals

class ChartSleepGuttersTest {
    private val density = Density(density = 1f, fontScale = 1f)

    @Test
    fun theSleepStripAddsExactly24DpToTheBottomGutterOnly() {
        val without = chartGutters(density, bandPresent = false, sleepPresent = false)
        val with = chartGutters(density, bandPresent = false, sleepPresent = true)

        assertEquals(without.bottom + 24f, with.bottom, 0.001f)
        assertEquals(24f, with.sleep, 0.001f)
        assertEquals(without.top, with.top)
        assertEquals(without.left, with.left)
        assertEquals(without.right, with.right)
    }

    @Test
    fun theSleepStripSitsBelowTheActivityBandAndBothAreAdded() {
        val band = chartGutters(density, bandPresent = true)
        val both = chartGutters(density, bandPresent = true, sleepPresent = true)

        assertEquals(band.bottom + 24f, both.bottom, 0.001f)
        assertEquals(band.band, both.band, 0.001f)
    }

    @Test
    fun theDefaultGuttersHaveNoSleepStripSoHomeKeepsItsHeightAndGutters() {
        val home = chartGutters(density, bandPresent = true)

        assertEquals(0f, home.sleep)
        assertEquals(home, chartGutters(density, bandPresent = true, sleepPresent = false))
    }

    @Test
    fun theCanvasMinimumHeightDoesNotDependOnSleep() {
        assertEquals(160, chartCanvasMinHeightDp(bandPresent = false))
        assertEquals(200, chartCanvasMinHeightDp(bandPresent = true))
    }
}
