package com.ddiary.model

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExponentialInsulinCurveTest {
    private val curves = listOf(
        ExponentialInsulinCurve(peakMinutes = 90.0, durationMinutes = 360.0, delayMinutes = 0.0),
        ExponentialInsulinCurve(peakMinutes = 105.0, durationMinutes = 360.0, delayMinutes = 0.0),
    )

    @Test
    fun activityIntegratesToOne() {
        for (curve in curves) {
            val step = 0.01
            var sum = 0.0
            var t = step / 2
            while (t < 360.0) {
                sum += curve.activity(t) * step
                t += step
            }
            assertEquals(1.0, sum, 1e-4)
        }
    }

    @Test
    fun activityPeaksAtGivenPeak() {
        for (curve in curves) {
            val peak = if (curve === curves[0]) 90.0 else 105.0
            var best = 0.0
            var bestAt = 0.0
            var t = 0.0
            while (t <= 360.0) {
                val a = curve.activity(t)
                if (a > best) {
                    best = a
                    bestAt = t
                }
                t += 0.1
            }
            assertTrue(abs(bestAt - peak) <= 1.0, "peak at $bestAt, expected $peak")
        }
    }

    @Test
    fun remainingIsOneAtAndBeforeDoseAndZeroAtAndAfterDuration() {
        for (curve in curves) {
            assertEquals(1.0, curve.remaining(-30.0), 1e-12)
            assertEquals(1.0, curve.remaining(0.0), 1e-12)
            assertEquals(0.0, curve.remaining(360.0), 1e-12)
            assertEquals(0.0, curve.remaining(500.0), 1e-12)
            assertEquals(0.0, curve.activity(-1.0), 1e-12)
            assertEquals(0.0, curve.activity(0.0), 1e-12)
            assertEquals(0.0, curve.activity(360.0), 1e-12)
            assertEquals(0.0, curve.activity(500.0), 1e-12)
        }
    }

    @Test
    fun remainingNeverIncreases() {
        for (curve in curves) {
            var previous = curve.remaining(-10.0)
            var t = -10.0
            while (t <= 400.0) {
                val current = curve.remaining(t)
                assertTrue(current <= previous + 1e-12, "remaining increased at $t")
                previous = current
                t += 0.5
            }
        }
    }

    @Test
    fun remainingAtThreeHoursMatchesSpec() {
        assertEquals(0.27, curves[0].remaining(180.0), 0.02)
        assertEquals(0.32, curves[1].remaining(180.0), 0.02)
    }

    @Test
    fun delayShiftsTheCurve() {
        val base = curves[0]
        val delayed = ExponentialInsulinCurve(peakMinutes = 90.0, durationMinutes = 360.0, delayMinutes = 20.0)
        assertEquals(1.0, delayed.remaining(20.0), 1e-12)
        assertEquals(0.0, delayed.activity(20.0), 1e-12)
        assertEquals(0.0, delayed.remaining(380.0), 1e-12)
        for (t in listOf(10.0, 90.0, 200.0, 300.0)) {
            assertEquals(base.activity(t), delayed.activity(t + 20.0), 1e-12)
            assertEquals(base.remaining(t), delayed.remaining(t + 20.0), 1e-12)
        }
    }

    @Test
    fun rejectsInvalidParameters() {
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(180.0, 360.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(200.0, 360.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(0.0, 360.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(-5.0, 360.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(90.0, 360.0, -1.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(Double.NaN, 360.0, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(90.0, Double.POSITIVE_INFINITY, 0.0) }
        assertFailsWith<IllegalArgumentException> { ExponentialInsulinCurve(90.0, 360.0, Double.NaN) }
    }

    @Test
    fun carriesItsVersion() {
        assertEquals(ModelVersion("insulin-action-exponential", 1), curves[0].version)
    }
}
