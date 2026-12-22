package com.ddiary.forecast

import com.ddiary.model.MealTiming
import com.ddiary.model.TimedMeal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec 0012 rules 6 and 10: slow = half absorbed 140 min or later (or never in the span), OR the 200 kcal arm. */
class SlowMealTest {
    private val engine = BaselineForecastEngine()
    private val mealTime = NOW_MS - 60 * MINUTE_MS

    private fun width(meal: TimedMeal?): Double {
        val point = engine.forecast(baselineContext(meals = listOfNotNull(meal))).points[12]
        return point.highMgDl - point.lowMgDl
    }

    private fun timingOf(meal: TimedMeal): MealTiming =
        baselineContext(meals = listOf(meal)).snapshot.mealTimings.single()

    private fun minutesToHalf(timing: MealTiming): Long =
        (assertNotNull(timing.halfAbsorbedAtMs) - timing.timeMs) / MINUTE_MS

    @Test
    fun aMealHalfAbsorbedAt140MinutesOrLaterWidensWithLittleFatProtein() {
        val meal = totalsMeal(mealTime, 250.0)
        val timing = timingOf(meal)
        assertTrue(timing.fatProteinKcal < FORMER_SLOW_KCAL)
        assertTrue(minutesToHalf(timing) >= 140)
        assertTrue(timing.isSlow())
        assertEquals(width(null) * 1.25, width(meal), 1e-9)
    }

    @Test
    fun aMealNotHalfAbsorbedWithinTheSpanIsSlow() {
        val meal = totalsMeal(mealTime, 1_500.0)
        assertNull(timingOf(meal).halfAbsorbedAtMs)
        assertEquals(width(null) * 1.25, width(meal), 1e-9)
    }

    @Test
    fun theFatProteinArmWidensAMealHalfAbsorbedBefore140Minutes() {
        val meal = totalsMeal(mealTime, 20.0, FORMER_SLOW_KCAL)
        val timing = timingOf(meal)
        assertTrue(minutesToHalf(timing) < 140)
        assertTrue(timing.isSlow())
        assertEquals(width(null) * 1.25, width(meal), 1e-9)
    }

    @Test
    fun aFastMealWithoutFatProteinDoesNotWiden() {
        val meal = totalsMeal(mealTime, 40.0)
        assertTrue(minutesToHalf(timingOf(meal)) < 140)
        assertFalse(timingOf(meal).isSlow())
        assertEquals(width(null), width(meal), 1e-9)
    }

    @Test
    fun theBacktestSlowGroupUsesTheSamePredicate() {
        val halfLate = totalsMeal(mealTime, 250.0)
        val fatFast = totalsMeal(mealTime, 20.0, FORMER_SLOW_KCAL)
        val fast = totalsMeal(mealTime, 40.0)
        val actual = mapOf(30 to 100.0)
        val cases = listOf(halfLate, fatFast, fast).map { backtestCase(actual = actual, meals = listOf(it)) }
        val report = ForecastBacktest.run(ConstantEngine(100.0), cases)
        assertEquals(2, report.stats(BacktestGroup.SLOW, 30)!!.engine.n)
        assertEquals(1, report.stats(BacktestGroup.FAST, 30)!!.engine.n)
    }
}
