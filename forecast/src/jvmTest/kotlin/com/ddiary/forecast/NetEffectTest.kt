package com.ddiary.forecast

import com.ddiary.model.BolusDose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LONG_RUN_MINUTES = 1_200L
private const val ONE_PERCENT = 0.01

class NetEffectTest {
    private fun effect(context: ForecastContext) = assertNotNull(NetEffect.from(context))

    private fun longRun(context: ForecastContext) =
        effect(context).effectBetween(NOW_MS, NOW_MS + LONG_RUN_MINUTES * MINUTE_MS)

    @Test
    fun noInsulinAndNoMealsGiveZeroEffect() {
        assertEquals(0.0, longRun(baselineContext()))
    }

    @Test
    fun oneBolusLowersByAboutIsfTimesUnitsAndNeverRaises() {
        val units = 4.0
        val context = baselineContext(snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, units, "novorapid"))))
        val net = effect(context)
        assertEquals(-TEST_ISF * units, longRun(context), TEST_ISF * units * ONE_PERCENT)
        var previous = 0.0
        for (minutes in 1..LONG_RUN_MINUTES step 15) {
            val value = net.effectBetween(NOW_MS, NOW_MS + minutes * MINUTE_MS)
            assertTrue(value <= previous + 1e-9)
            previous = value
        }
    }

    @Test
    fun oneMealRaisesByAboutCarbFactorTimesCarbs() {
        val carbs = 50.0
        val context = baselineContext(meals = listOf(ForecastMeal(NOW_MS, carbs, MealSpeedClass.FAST)))
        assertEquals(TEST_CARB_FACTOR * carbs, longRun(context), TEST_CARB_FACTOR * carbs * ONE_PERCENT)
    }

    @Test
    fun slowMealRisesLaterThanFastMeal() {
        val horizon = NOW_MS + 60 * MINUTE_MS
        fun rise(speed: MealSpeedClass) =
            effect(baselineContext(meals = listOf(ForecastMeal(NOW_MS, 50.0, speed)))).effectBetween(NOW_MS, horizon)
        assertTrue(rise(MealSpeedClass.FAST) > rise(MealSpeedClass.SLOW))
    }

    @Test
    fun hypotheticalDoseOfZeroEqualsTheLiveResult() {
        val live = baselineContext(snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, 2.0, "novorapid"))))
        val zero = live.copy(hypotheticalDoses = listOf(HypotheticalDose(NOW_MS, 0.0, "novorapid")))
        assertEquals(longRun(live), longRun(zero))
    }

    @Test
    fun hypotheticalDoseLowersTheCurve() {
        val live = baselineContext(meals = listOf(ForecastMeal(NOW_MS, 30.0, MealSpeedClass.FAST)))
        val whatIf = live.copy(hypotheticalDoses = listOf(HypotheticalDose(NOW_MS, 2.0, "novorapid")))
        val hour = NOW_MS + 60 * MINUTE_MS
        assertTrue(effect(whatIf).effectBetween(NOW_MS, hour) < effect(live).effectBetween(NOW_MS, hour))
    }

    @Test
    fun futureDoseActsFromItsOwnTime() {
        val later = NOW_MS + 30 * MINUTE_MS
        val context = baselineContext(snapshot = baselineSnapshot(listOf(BolusDose(later, 2.0, "novorapid"))))
        assertEquals(0.0, effect(context).effectBetween(NOW_MS, later))
    }

    @Test
    fun missingParametersGiveNoEffectModel() {
        assertNull(NetEffect.from(baselineContext(snapshot = baselineSnapshot(isf = null))))
        assertNull(NetEffect.from(baselineContext(snapshot = baselineSnapshot(carbFactor = null))))
    }

    @Test
    fun healthFollowsTheDocumentedOrder() {
        val missing = baselineSnapshot(isf = null)
        val oldReadings = listOf(ForecastReading(NOW_MS - 21 * MINUTE_MS, 120.0))
        val borderReadings = listOf(ForecastReading(NOW_MS - 20 * MINUTE_MS, 120.0))
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, forecastHealth(baselineContext(readings = emptyList())))
        val noReadingsNoIsf = baselineContext(readings = emptyList(), snapshot = missing)
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, forecastHealth(noReadingsNoIsf))
        assertEquals(ForecastHealth.STALE, forecastHealth(baselineContext(readings = oldReadings)))
        assertEquals(ForecastHealth.STALE, forecastHealth(baselineContext(readings = oldReadings, snapshot = missing)))
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, forecastHealth(baselineContext(snapshot = missing)))
        assertEquals(ForecastHealth.OK, forecastHealth(baselineContext(readings = borderReadings)))
    }
}
