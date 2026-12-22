package com.ddiary.forecast

import com.ddiary.model.BolusDose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val TOLERANCE = 1e-6

class CentralCurveTest {
    private fun central(context: ForecastContext): List<Double> {
        val net = assertNotNull(NetEffect.from(context))
        val start = assertNotNull(ReadingSmoother.smooth(context.readings, context.nowMs))
        return CentralCurve.build(context, net, start)
    }

    private fun ramp(slope: Double, fromMinute: Int = -60, end: Double = 150.0) =
        (fromMinute..0 step 5).map { ForecastReading(NOW_MS + it * MINUTE_MS, end + slope * it) }

    private fun at(curve: List<Double>, minutes: Int) = curve[minutes / GRID_STEP_MINUTES]

    private fun strongInsulin() = baselineSnapshot(listOf(BolusDose(NOW_MS - 30 * MINUTE_MS, 2.0, "novorapid")))

    @Test
    fun flatSeriesWithoutModelEffectsIsFlat() {
        val curve = central(baselineContext())
        assertEquals(49, curve.size)
        curve.forEach { assertEquals(120.0, it, TOLERANCE) }
    }

    private fun start(context: ForecastContext) = assertNotNull(ReadingSmoother.smooth(context.readings, context.nowMs))

    @Test
    fun trendMovesOnThenStaysFlatAndNeverTurnsBack() {
        for (slope in listOf(2.0, -2.0)) {
            val context = baselineContext(readings = ramp(slope))
            val curve = central(context)
            val begin = at(curve, 0)
            val steps = curve.map { (it - begin) * slope }
            steps.zipWithNext().forEach { (a, b) ->
                assertTrue(b >= a - TOLERANCE, "turned back for slope $slope: $curve")
            }
            assertTrue(steps.all { it >= -TOLERANCE }, "returned towards the start for slope $slope: $curve")
            assertEquals(at(curve, 20), at(curve, 240), TOLERANCE)
            val rate = start(context).ratePerMinute
            assertEquals(12.5 * rate, at(curve, 240) - begin, 0.1)
            assertTrue(at(curve, 10) * slope > at(curve, 5) * slope && at(curve, 5) * slope > begin * slope)
        }
    }

    @Test
    fun fromTwentyMinutesTheChangePerStepIsTheNetEffect() {
        val meal = totalsMeal(NOW_MS, 60.0, FORMER_SLOW_KCAL)
        val cases = listOf(
            baselineContext(readings = ramp(1.0), snapshot = strongInsulin()),
            baselineContext(readings = ramp(1.0), meals = listOf(meal)),
        )
        for (context in cases) {
            val net = assertNotNull(NetEffect.from(context))
            val curve = central(context)
            for (minutes in 20 until 240 step GRID_STEP_MINUTES) {
                val from = NOW_MS + minutes * MINUTE_MS
                val expected = net.effectBetween(from, from + GRID_STEP_MINUTES * MINUTE_MS)
                val change = at(curve, minutes + GRID_STEP_MINUTES) - at(curve, minutes)
                assertEquals(expected, change, TOLERANCE, "at $minutes")
            }
        }
    }

    @Test
    fun clampingDrawsTheBoundWhileTheRunningValueIsBelowItAndNeverStoresIt() {
        val snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS - 30 * MINUTE_MS, 10.0, "novorapid")))
        val context = baselineContext(
            readings = flatReadings(60.0),
            snapshot = snapshot,
            meals = listOf(totalsMeal(NOW_MS - 20 * MINUTE_MS, 150.0, FORMER_SLOW_KCAL)),
        )
        val net = assertNotNull(NetEffect.from(context))
        val curve = central(context)
        var running = 60.0
        val runs = (0..48).map { step ->
            if (step > 0) {
                val from = NOW_MS + (step - 1) * GRID_STEP_MINUTES * MINUTE_MS
                val weight = CentralCurve.momentumWeight((2 * step - 1) * GRID_STEP_MINUTES / 2.0)
                running += (1.0 - weight) * net.effectBetween(from, from + GRID_STEP_MINUTES * MINUTE_MS)
            }
            running
        }
        val below = runs.indexOfFirst { it < MIN_FORECAST_MG_DL }
        assertTrue(below >= 0, "running value never below the bound: $runs")
        val back = (below until runs.size).firstOrNull { runs[it] > MIN_FORECAST_MG_DL }
        assertNotNull(back, "running value never back above the bound: $runs")
        for (i in below until back) assertEquals(MIN_FORECAST_MG_DL, curve[i], TOLERANCE, "step $i")
        assertEquals(runs[back], curve[back], TOLERANCE)
    }

    @Test
    fun risingSeriesWithStrongInsulinTurnsSmoothly() {
        val curve = central(baselineContext(readings = ramp(1.0), snapshot = strongInsulin()))
        val slopes = curve.zipWithNext { a, b -> (b - a) / GRID_STEP_MINUTES }
        val worst = slopes.zipWithNext { a, b -> kotlin.math.abs(b - a) }.max()
        assertTrue(worst <= 1.5, "largest slope change $worst, slopes $slopes")
        assertTrue(at(curve, 120) < at(curve, 20))
    }

    @Test
    fun centralValueIsClampedToTheBounds() {
        val low = baselineContext(
            readings = flatReadings(30.0),
            snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, 10.0, "novorapid"))),
        )
        assertEquals(MIN_FORECAST_MG_DL, central(low).min())
    }

    @Test
    fun balancedSlowMealWithBolusDipsBelowStartWithinTwoHours() {
        val snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, 6.0, "novorapid")))
        val meal = totalsMeal(NOW_MS, 80.0, FORMER_SLOW_KCAL)
        val context = baselineContext(snapshot = snapshot, meals = listOf(meal))
        val curve = central(context)
        val start = at(curve, 0)
        val dipped = (40..120 step GRID_STEP_MINUTES).any { at(curve, it) < start }
        assertTrue(dipped, "curve at 40..120: ${(40..120 step 5).map { at(curve, it) }}, start $start")
    }
}
