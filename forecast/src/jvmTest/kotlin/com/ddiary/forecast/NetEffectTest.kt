package com.ddiary.forecast

import com.ddiary.domain.meal.MealTexture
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
        val context = baselineContext(meals = listOf(totalsMeal(NOW_MS, carbs)))
        assertEquals(TEST_CARB_FACTOR * carbs, longRun(context), TEST_CARB_FACTOR * carbs * ONE_PERCENT)
    }

    @Test
    fun slowMealRisesLaterThanFastMeal() {
        val horizon = NOW_MS + 60 * MINUTE_MS
        fun rise(fatProteinKcal: Double): Double {
            val context = baselineContext(meals = listOf(totalsMeal(NOW_MS, 50.0, fatProteinKcal)))
            return effect(context).effectBetween(NOW_MS, horizon)
        }
        assertTrue(rise(0.0) > rise(FORMER_SLOW_KCAL))
    }

    @Test
    fun hypotheticalDoseOfZeroEqualsTheLiveResult() {
        val live = baselineContext(snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS, 2.0, "novorapid"))))
        val zero = live.copy(hypotheticalDoses = listOf(HypotheticalDose(NOW_MS, 0.0, "novorapid")))
        assertEquals(longRun(live), longRun(zero))
    }

    @Test
    fun hypotheticalDoseLowersTheCurve() {
        val live = baselineContext(meals = listOf(totalsMeal(NOW_MS, 30.0)))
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

    @Test
    fun theRateIsCarbFactorTimesTheSnapshotsCarbAppearance() {
        val meal = componentMeal(
            NOW_MS,
            listOf(mealPart(20.0, MealTexture.LIQUID, 0.05), mealPart(6.0, MealTexture.SOLID, null, 265.0)),
        )
        val context = baselineContext(meals = listOf(meal))
        val net = effect(context)
        val minutes = listOf(2L, 20L, 45L, 90L)
        minutes.forEach {
            val timeMs = NOW_MS + it * MINUTE_MS
            val expected = TEST_CARB_FACTOR * context.snapshot.carbAppearance.rateAt(timeMs)
            assertEquals(expected, net.ratePerMinute(timeMs), 1e-12)
        }
        assertTrue(net.ratePerMinute(NOW_MS + 20 * MINUTE_MS) > 0.0)
        val total = TEST_CARB_FACTOR * 26.0
        assertEquals(total, longRun(context), total * ONE_PERCENT)
    }
}
