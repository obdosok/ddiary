package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingSmootherTest {
    @Test
    fun singleReadingIsItselfWithZeroRate() {
        val start = assertNotNull(ReadingSmoother.smooth(listOf(ForecastReading(NOW_MS, 133.0)), NOW_MS))
        assertEquals(133.0, start.valueMgDl)
        assertEquals(0.0, start.ratePerMinute)
    }

    @Test
    fun noReadingInTheWindowGivesNull() {
        val old = listOf(ForecastReading(NOW_MS - 61 * MINUTE_MS, 100.0))
        assertNull(ReadingSmoother.smooth(old, NOW_MS))
    }

    @Test
    fun noiseFreeRampKeepsItsSlopeWithinTenPercent() {
        val slope = 1.5
        val ramp = (-60..0 step 5).map { ForecastReading(NOW_MS + it * MINUTE_MS, 150.0 + slope * it) }
        val start = assertNotNull(ReadingSmoother.smooth(ramp, NOW_MS))
        assertEquals(slope, start.ratePerMinute, slope * 0.1)
        assertEquals(150.0, start.valueMgDl)
    }

    @Test
    fun irregularStepsStillFollowTheRamp() {
        val slope = -1.0
        val minutes = listOf(-58, -47, -45, -30, -29, -12, -3, 0)
        val ramp = minutes.map { ForecastReading(NOW_MS + it * MINUTE_MS, 200.0 + slope * it) }
        val start = assertNotNull(ReadingSmoother.smooth(ramp, NOW_MS))
        assertEquals(slope, start.ratePerMinute, 0.1)
    }

    @Test
    fun rateIsClampedToFiveMgDlPerMinute() {
        val steep = (-10..0).map { ForecastReading(NOW_MS + it * MINUTE_MS, 300.0 + 10.0 * it) }
        val start = assertNotNull(ReadingSmoother.smooth(steep, NOW_MS))
        assertEquals(5.0, start.ratePerMinute)
    }

    @Test
    fun aSharpTurnStartsAtTheNewestReadingAndOnlyTheRateIsSmoothed() {
        val values = List(20) { 94.0 - it } + listOf(75.0, 79.0, 80.0, 82.0, 85.0, 89.0, 93.0)
        val readings = values.mapIndexed { i, value ->
            ForecastReading(NOW_MS - (values.lastIndex - i) * MINUTE_MS, value)
        }
        val start = assertNotNull(ReadingSmoother.smooth(readings, NOW_MS))
        assertEquals(93.0, start.valueMgDl)
        // The last minutes rise by about 3 mg/dL per minute; the smoothed rate follows with caution.
        assertTrue(start.ratePerMinute in 0.0..2.0, "rate ${start.ratePerMinute}")
    }

    @Test
    fun readingsOlderThanAnHourAreIgnored() {
        val readings = listOf(ForecastReading(NOW_MS - 90 * MINUTE_MS, 300.0), ForecastReading(NOW_MS, 100.0))
        val start = assertNotNull(ReadingSmoother.smooth(readings, NOW_MS))
        assertEquals(100.0, start.valueMgDl)
        assertEquals(0.0, start.ratePerMinute)
    }
}
