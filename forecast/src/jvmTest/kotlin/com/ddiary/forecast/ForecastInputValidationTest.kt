package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ForecastInputValidationTest {
    private fun rejects(block: () -> Unit) {
        assertFailsWith<IllegalArgumentException> { block() }
    }

    @Test
    fun readingMgDlMustBeFiniteAndPositive() {
        ForecastReading(0, 0.1)
        rejects { ForecastReading(0, 0.0) }
        rejects { ForecastReading(0, -1.0) }
        rejects { ForecastReading(0, Double.NaN) }
        rejects { ForecastReading(0, Double.POSITIVE_INFINITY) }
    }

    @Test
    fun mealCarbsMustBeFiniteAndNotNegative() {
        ForecastMeal(0, 0.0, MealSpeedClass.FAST)
        rejects { ForecastMeal(0, -0.1, MealSpeedClass.FAST) }
        rejects { ForecastMeal(0, Double.NaN, MealSpeedClass.SLOW) }
        rejects { ForecastMeal(0, Double.POSITIVE_INFINITY, MealSpeedClass.SLOW) }
    }

    @Test
    fun hypotheticalDoseUnitsAreWithinZeroToTen() {
        HypotheticalDose(0, 0.0, "i")
        HypotheticalDose(0, 10.0, "i")
        rejects { HypotheticalDose(0, -0.1, "i") }
        rejects { HypotheticalDose(0, 10.1, "i") }
        rejects { HypotheticalDose(0, Double.NaN, "i") }
        rejects { HypotheticalDose(0, Double.POSITIVE_INFINITY, "i") }
    }

    @Test
    fun contextHorizonIsOneTo240() {
        context(horizonMinutes = 1)
        context(horizonMinutes = 240)
        rejects { context(horizonMinutes = 0) }
        rejects { context(horizonMinutes = 241) }
    }

    @Test
    fun contextReadingsAreOldestFirst() {
        context(listOf(ForecastReading(1, 100.0), ForecastReading(1, 101.0), ForecastReading(2, 102.0)))
        rejects { context(listOf(ForecastReading(2, 100.0), ForecastReading(1, 101.0))) }
    }

    @Test
    fun contextExtrasAreFinite() {
        context(extras = mapOf("a" to 1.0))
        rejects { context(extras = mapOf("a" to Double.NaN)) }
        rejects { context(extras = mapOf("a" to Double.NEGATIVE_INFINITY)) }
    }

    @Test
    fun pointBandIsOrderedAndFinite() {
        ForecastPoint(0, 100.0, 100.0, 100.0)
        rejects { ForecastPoint(0, 100.0, 100.1, 120.0) }
        rejects { ForecastPoint(0, 100.0, 80.0, 99.9) }
        rejects { ForecastPoint(0, Double.NaN, 80.0, 120.0) }
        rejects { ForecastPoint(0, 100.0, Double.NEGATIVE_INFINITY, 120.0) }
        rejects { ForecastPoint(0, 100.0, 80.0, Double.POSITIVE_INFINITY) }
    }
}
