package com.ddiary.forecast

import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals

class DextroseVisibilityTest {
    private val now = 10_000_000L
    private val minute = 60_000L

    private fun reading(mgDl: Double?, ageMin: Long = 0) =
        DextroseReading(mgDl?.let { GlucoseValue.fromMgDl(it) }, now - ageMin * minute)

    private fun point(afterMin: Long, mgDl: Double) =
        ForecastPoint(now + afterMin * minute, mgDl, mgDl - 5, mgDl + 5)

    private fun visible(r: DextroseReading?, falling: Boolean = false, points: List<ForecastPoint> = emptyList()) =
        isDextroseRowVisible(r, falling, points, now)

    @Test
    fun belowSeventyShowsAndExactlySeventyHides() {
        assertEquals(true, visible(reading(69.9)))
        assertEquals(false, visible(reading(70.0)))
        assertEquals(false, visible(reading(70.0), falling = true))
        assertEquals(false, visible(reading(120.0)))
    }

    @Test
    fun loReadingShows() {
        assertEquals(true, visible(reading(null)))
    }

    @Test
    fun staleReadingHidesAtTwentyOneMinutesAndShowsAtTwenty() {
        assertEquals(true, visible(reading(60.0, ageMin = 20)))
        assertEquals(false, visible(reading(60.0, ageMin = 21)))
        assertEquals(false, visible(reading(null, ageMin = 21)))
    }

    @Test
    fun noReadingHides() {
        assertEquals(false, visible(null))
    }

    @Test
    fun fallingWithForecastReachingSeventyWithinThirtyMinutesShows() {
        val points = listOf(point(15, 85.0), point(30, 70.0))
        assertEquals(true, visible(reading(90.0), falling = true, points = points))
        assertEquals(true, visible(reading(90.0), falling = true, points = listOf(point(10, 60.0))))
    }

    @Test
    fun crossingAtThirtyFiveMinutesDoesNotShow() {
        assertEquals(false, visible(reading(90.0), falling = true, points = listOf(point(35, 65.0))))
    }

    @Test
    fun notFallingIgnoresTheForecast() {
        assertEquals(false, visible(reading(90.0), falling = false, points = listOf(point(10, 60.0))))
    }

    @Test
    fun noForecastOnlyTheFirstCaseApplies() {
        assertEquals(false, visible(reading(90.0), falling = true))
        assertEquals(true, visible(reading(65.0), falling = true))
    }

    @Test
    fun forecastBelowSeventyIsNotEnoughWhenTheReadingIsStale() {
        assertEquals(false, visible(reading(90.0, ageMin = 25), falling = true, points = listOf(point(10, 60.0))))
    }
}
