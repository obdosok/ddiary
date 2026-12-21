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

    @Test
    fun risingSeriesContinuesTheSlopeThenFlattensWithoutDrift() {
        val curve = central(baselineContext(readings = ramp(1.0)))
        val start = at(curve, 0)
        assertTrue(at(curve, 10) > at(curve, 5) && at(curve, 5) > start)
        val residual = 30.0
        assertEquals(at(curve, 20) - residual * (1 - 20.0 / 60), at(curve, 60), 0.5)
        assertEquals(start, at(curve, 60), 0.5)
        assertEquals(at(curve, 60), at(curve, 240), TOLERANCE)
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
    fun retrospectiveCorrectionIsZeroWithoutAReadingNearThirtyMinutesAgo() {
        val readings = ramp(1.0, fromMinute = -15)
        val context = baselineContext(readings = readings)
        val net = assertNotNull(NetEffect.from(context))
        val start = assertNotNull(ReadingSmoother.smooth(readings, NOW_MS))
        assertEquals(0.0, CentralCurve.residual(context, net, start))
        assertEquals(start.valueMgDl, at(central(context), 60), TOLERANCE)
    }

    @Test
    fun retrospectiveCorrectionFadesToZeroAtSixtyMinutes() {
        val flatThenJump = flatReadings(100.0, spanMinutes = 60).dropLast(1) + ForecastReading(NOW_MS, 140.0)
        val context = baselineContext(readings = flatThenJump)
        val net = assertNotNull(NetEffect.from(context))
        val start = assertNotNull(ReadingSmoother.smooth(flatThenJump, NOW_MS))
        assertTrue(CentralCurve.residual(context, net, start) > 0.0)
        assertEquals(start.valueMgDl, at(central(context), 60), TOLERANCE)
    }

    @Test
    fun residualIsClampedToFortyMgDl() {
        val readings = ramp(3.0, end = 300.0)
        val context = baselineContext(readings = readings)
        val net = assertNotNull(NetEffect.from(context))
        val start = assertNotNull(ReadingSmoother.smooth(readings, NOW_MS))
        assertEquals(40.0, CentralCurve.residual(context, net, start))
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
    fun balancedSlowMealWithBolusDipsBelowStartWithinFortyToSixtyMinutes() {
        val snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, 6.0, "novorapid")))
        val meal = ForecastMeal(NOW_MS, 80.0, MealSpeedClass.SLOW)
        val context = baselineContext(snapshot = snapshot, meals = listOf(meal))
        val curve = central(context)
        val start = at(curve, 0)
        val dipped = (40..60 step GRID_STEP_MINUTES).any { at(curve, it) < start }
        assertTrue(dipped, "curve at 40..60: ${(40..60 step 5).map { at(curve, it) }}, start $start")
    }
}
