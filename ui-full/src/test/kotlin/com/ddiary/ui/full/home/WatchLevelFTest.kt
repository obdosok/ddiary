package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchLevelFTest {
    private fun point(minutes: Long, mgDl: Double, spread: Double = 30.0) =
        WatchForecastPoint(NOW + minutes * MINUTE, mgDl, mgDl - spread, mgDl + spread)

    private val hourAhead = (5L..60L step 5L).map { point(it, 100.0 + it) }

    private fun forecast(
        points: List<WatchForecastPoint>? = hourAhead,
        latestAgeMin: Long? = 2,
        unit: DisplayUnit = DisplayUnit.MG_DL,
    ) = watchForecast(points, latestAgeMin?.let { NOW - it * MINUTE }, NOW, unit)

    @Test
    fun iobIsOneDecimalAndUnitSuffixWithADot() {
        assertEquals("1.2u", watchIob(1.24))
        assertEquals("0.0u", watchIob(0.0))
        assertEquals("12.5u", watchIob(12.5))
        assertNull(watchIob(Double.NaN))
    }

    @Test
    fun threeLinesWithTheirColoursInMgDl() {
        val lines = forecast().lines
        assertEquals(listOf("predict", "predLo", "predHi"), lines.map { it.name })
        assertEquals(listOf("0xBB86FC", "0x4A3670", "0x4A3670"), lines.map { it.color })
        assertEquals(NOW + 5 * MINUTE to 105.0, lines[0].points.first())
        assertEquals(NOW + 5 * MINUTE to 75.0, lines[1].points.first())
        assertEquals(NOW + 60 * MINUTE to 190.0, lines[2].points.last())
    }

    @Test
    fun linesAreInMmolWhenTheDisplayUnitIs() {
        val first = forecast(unit = DisplayUnit.MMOL_L).lines[0].points.first().second
        assertEquals(105.0 / 18.0, first, 0.05)
    }

    @Test
    fun onlyPointsAfterNowAndUpToAnHourAreDrawn() {
        val points = listOf(point(-5, 100.0), point(0, 100.0), point(30, 110.0), point(60, 120.0), point(65, 130.0))
        val predict = forecast(points).lines[0].points
        assertEquals(listOf(NOW + 30 * MINUTE, NOW + 60 * MINUTE), predict.map { it.first })
        assertEquals(NOW + 60 * MINUTE, forecast(points).endMs)
    }

    @Test
    fun endIsTheLastPredictPointAndNullWithoutLines() {
        assertEquals(NOW + 60 * MINUTE, forecast().endMs)
        assertNull(forecast(null).endMs)
        assertNull(forecast(emptyList()).endMs)
    }

    @Test
    fun hintIsTheValueNearestAnHourAheadWithItsBandInMgDl() {
        assertEquals(WatchForecastHint("160", "130", "190"), forecast().hint)
    }

    @Test
    fun hintInMmolHasOneDecimal() {
        assertEquals(WatchForecastHint("8.9", "7.2", "10.5"), forecast(unit = DisplayUnit.MMOL_L).hint)
    }

    @Test
    fun hintNeedsAPointWithinFiveMinutesOfAnHourAheadButTheLinesStillDraw() {
        val short = (5L..50L step 5L).map { point(it, 100.0) }
        val result = forecast(short)
        assertNull(result.hint)
        assertEquals(10, result.lines[0].points.size)
        assertEquals(WatchForecastHint("100", "70", "130"), forecast((5L..55L step 5L).map { point(it, 100.0) }).hint)
    }

    @Test
    fun noForecastGivesNothing() {
        assertEquals(WatchForecast.NONE, forecast(null))
        assertEquals(WatchForecast.NONE, forecast(emptyList()))
    }

    @Test
    fun aReadingOlderThanFifteenMinutesOrMissingGivesNothing() {
        assertEquals(WatchForecast.NONE, forecast(latestAgeMin = 16))
        assertEquals(WatchForecast.NONE, forecast(latestAgeMin = null))
        assertEquals(false, forecast(latestAgeMin = 15) == WatchForecast.NONE)
    }

    @Test
    fun forecastLinesGoBeforeTheTargetGuides() {
        val base = listOf(
            WatchGraphLine("high", "0xFFFF00", emptyList()),
            WatchGraphLine("lineLow", "0x424242", listOf(1L to 70.0)),
            WatchGraphLine("lineHigh", "0x424242", listOf(1L to 180.0)),
        )
        val merged = withForecastLines(base, forecast().lines)
        assertEquals(listOf("high", "predict", "predLo", "predHi", "lineLow", "lineHigh"), merged.map { it.name })
        assertEquals(base, withForecastLines(base, emptyList()))
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val MINUTE = 60_000L
    }
}
