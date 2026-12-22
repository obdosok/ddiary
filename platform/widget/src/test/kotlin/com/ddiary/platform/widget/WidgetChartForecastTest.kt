package com.ddiary.platform.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetChartForecastTest {
    private fun point(minutesAhead: Long, mgDl: Double = 120.0, spread: Double = 20.0) =
        WidgetForecastPoint(NOW + minutesAhead * MINUTE, mgDl, mgDl - spread, mgDl + spread)

    private fun chart(forecast: List<WidgetForecastPoint>?, vararg ages: Long) =
        buildWidgetChart(ages.map { reading(it) }, NOW, 300f, 100f, ChartOverlays(forecast = forecast))

    @Test
    fun withoutAForecastTheWindowIsTheFourHoursOnly() {
        val plain = chart(null, 240, 0)

        assertNull(plain.forecast)
        assertEquals(300f, plain.strands.flatten().last().x)
        assertEquals(WIDGET_WINDOW_MS, widgetWindowEndMs(NOW, forecastShown = false) - (NOW - WIDGET_WINDOW_MS))
    }

    @Test
    fun withAForecastTheWindowGrowsByOneHour() {
        val result = chart(listOf(point(5), point(60)), 240, 0)

        assertEquals(NOW + 60 * MINUTE, widgetWindowEndMs(NOW, forecastShown = true))
        assertEquals(0f, result.strands.flatten().first().x)
        assertEquals(240f, result.strands.flatten().last().x, 0.01f)
        assertEquals(240f, result.forecast!!.nowX, 0.01f)
        assertEquals(300f, result.forecast!!.line.last().x, 0.01f)
    }

    @Test
    fun forecastPointsOutsideTheNextHourAreDropped() {
        val result = chart(listOf(point(0), point(5), point(61)), 10)

        assertEquals(1, result.forecast!!.line.size)
    }

    @Test
    fun bandIsTheUpperEdgeThenTheLowerEdgeBackwards() {
        val band = chart(listOf(point(5), point(10)), 10).forecast!!.band

        assertEquals(4, band.size)
        assertTrue(band[0].y < band[3].y)
        assertEquals(band[0].x, band[3].x)
        assertEquals(band[1].x, band[2].x)
    }

    @Test
    fun yRangeCoversTheBandWithinTheExistingLimits() {
        val high = chart(listOf(point(5, mgDl = 280.0, spread = 40.0)), 10).forecast!!
        assertTrue(high.band.all { it.y >= 0f })
        assertTrue(high.band.minOf { it.y } > 0f)

        val beyond = chart(listOf(point(5, mgDl = 600.0, spread = 100.0)), 10).forecast!!
        assertEquals(0f, beyond.band.minOf { it.y })
    }

    @Test
    fun anEmptyForecastDrawsNothing() {
        assertNull(chart(emptyList(), 10).forecast)
        assertNotNull(chart(listOf(point(5)), 10).forecast)
    }
}
