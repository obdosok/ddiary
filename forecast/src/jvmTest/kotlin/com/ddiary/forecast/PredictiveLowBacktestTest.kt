package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val STEP = 5
private const val LOW_BOUND = 70.0
private const val NORMAL = 100.0
private const val LOW = 60.0
private const val DAY_MINUTES = 24 * 60

/** Reads minutes after [NOW_MS]; predicts a fall below the bound at the next grid point while [falls] holds. */
private class FallEngine(private val falls: (Int) -> Boolean) : GlucoseForecastEngine {
    override val modelId = "fall-stub"
    override val modelVersion = 1

    override fun forecast(context: ForecastContext): ForecastResult {
        val minute = ((context.nowMs - NOW_MS) / MINUTE_MS).toInt()
        val value = if (falls(minute)) LOW else context.readings.last().mgDl
        val points = (1..4).map { ForecastPoint(context.nowMs + it * STEP * MINUTE_MS, value, value - 1, value + 1) }
        return ForecastResult(points, modelId, modelVersion, emptyList(), ForecastHealth.OK, null, NO_BASIS)
    }
}

private fun series(minutes: Int, lowRanges: List<IntRange>) = (0..minutes step STEP).map { m ->
    ForecastReading(NOW_MS + m * MINUTE_MS, if (lowRanges.any { m in it }) LOW else NORMAL)
}

private fun casesOf(readings: List<ForecastReading>) =
    readings.map { backtestCase(nowMs = it.timeMs, currentMgDl = it.mgDl) }

private fun replay(
    readings: List<ForecastReading>,
    falls: (Int) -> Boolean,
) = PredictiveLowBacktest.run(FallEngine(falls), casesOf(readings), readings, LOW_BOUND)

class PredictiveLowBacktestTest {
    private val twoFalls = listOf(100..120, 300..320)

    @Test
    fun predictedFallsGiveFullRecallAndNoFalseAlerts() {
        val report = replay(series(400, twoFalls)) { it in 85..95 || it in 285..295 }
        assertEquals(2, report.events)
        assertEquals(2, report.detected)
        assertEquals(1.0, report.recall)
        assertEquals(2, report.alerts)
        assertEquals(0, report.falseAlerts)
        assertTrue(report.meetsReleaseGate)
    }

    @Test
    fun aFallThatDoesNotHappenIsAFalseAlertCountedOverTheSpan() {
        val readings = series(2 * DAY_MINUTES, twoFalls)
        val report = replay(readings) { it in 85..95 || it in 285..295 || it in 500..510 || it in 900..910 }
        assertEquals(4, report.alerts)
        assertEquals(2, report.falseAlerts)
        assertEquals(2.0, report.days, 1e-9)
        assertEquals(1.0, report.falseAlertsPerDay, 1e-9)
        assertEquals(1.0, report.recall)
    }

    @Test
    fun aShortSpanCountsAsOneDay() {
        val report = replay(series(300, emptyList())) { it in 100..110 }
        assertEquals(1, report.falseAlerts)
        assertEquals(1.0, report.days, 0.0)
        assertEquals(1.0, report.falseAlertsPerDay, 1e-9)
    }

    @Test
    fun aMissedFallHalvesTheRecall() {
        val report = replay(series(400, twoFalls)) { it in 85..95 }
        assertEquals(2, report.events)
        assertEquals(1, report.detected)
        assertEquals(0.5, report.recall)
        assertFalse(report.meetsReleaseGate)
    }

    @Test
    fun noEventsGiveNullRecallAndFailTheGate() {
        val report = replay(series(100, emptyList())) { false }
        assertEquals(0, report.events)
        assertNull(report.recall)
        assertFalse(report.meetsReleaseGate)
    }

    @Test
    fun anAlertTooEarlyIsFalse() {
        val report = replay(series(400, listOf(300..320))) { it in 200..210 }
        assertEquals(1, report.falseAlerts)
        assertEquals(0, report.detected)
    }

    @Test
    fun eventsNeedAnHourAboveTheBound() {
        fun events(vararg lows: IntRange) =
            PredictiveLowBacktest.run(FallEngine { false }, emptyList(), series(400, lows.toList()), LOW_BOUND).events
        assertEquals(1, events(100..105, 155..160))
        assertEquals(1, events(100..105, 160..165))
        assertEquals(2, events(100..105, 165..170))
        assertEquals(1, events(0..30))
        assertEquals(2, events(0..10, 200..210))
    }

    @Test
    fun releaseGateBoundaries() {
        fun gate(detected: Int, falseAlerts: Int, days: Double = 1.0) =
            PredictiveLowReport(5, detected, emptyList(), falseAlerts, days)
        assertTrue(gate(4, 0).meetsReleaseGate)
        assertFalse(gate(3, 0).meetsReleaseGate)
        assertTrue(PredictiveLowReport(100, 80, emptyList(), 1, 1.0).meetsReleaseGate)
        assertFalse(PredictiveLowReport(100, 79, emptyList(), 0, 1.0).meetsReleaseGate)
        assertFalse(PredictiveLowReport(100, 100, emptyList(), 3, 2.0).meetsReleaseGate)
        assertTrue(PredictiveLowReport(100, 100, emptyList(), 2, 2.0).meetsReleaseGate)
        assertFalse(PredictiveLowReport(100, 100, emptyList(), 2, 1.99).meetsReleaseGate)
    }

    @Test
    fun theRealEvaluatorMutesForThirtyMinutes() {
        val report = replay(series(400, emptyList())) { it in 200..300 }
        assertEquals(3, report.alerts)
        assertTrue(report.alertTimesMs.zipWithNext().all { (a, b) -> b - a >= 30 * MINUTE_MS })
    }
}
