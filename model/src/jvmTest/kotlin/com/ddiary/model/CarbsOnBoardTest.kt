package com.ddiary.model

import kotlin.math.E
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarbsOnBoardTest {
    private val tolerance = 1e-9
    private val mealTime = 1_000_000L
    private fun minutes(m: Double): Long = (m * 60_000).toLong()

    @Test
    fun hasVersionOfTheHovorkaModel() {
        assertEquals(ModelVersion("carb-absorption-hovorka", 2), CarbsOnBoard.version)
    }

    @Test
    fun noMealsMeansNothingOnBoard() {
        assertEquals(0.0, CarbsOnBoard.at(mealTime, emptyList()), tolerance)
        assertEquals(0.0, CarbsOnBoard.appearanceRate(mealTime, emptyList()), tolerance)
    }

    @Test
    fun fullCarbsAtAndBeforeTheMeal() {
        val meal = MealCarbs(mealTime, 60.0)
        assertEquals(60.0, CarbsOnBoard.at(mealTime, listOf(meal)), tolerance)
        assertEquals(60.0, CarbsOnBoard.at(mealTime - minutes(30.0), listOf(meal)), tolerance)
        assertEquals(0.0, CarbsOnBoard.appearanceRate(mealTime, listOf(meal)), tolerance)
        assertEquals(0.0, CarbsOnBoard.appearanceRate(mealTime - minutes(30.0), listOf(meal)), tolerance)
    }

    @Test
    fun onBoardNeverIncreasesAfterTheMeal() {
        val meal = MealCarbs(mealTime, 50.0)
        var previous = Double.MAX_VALUE
        for (step in 0..600) {
            val value = CarbsOnBoard.at(mealTime + minutes(step * 0.5), listOf(meal))
            assertTrue(value <= previous + tolerance, "COB increased at step $step")
            previous = value
        }
    }

    @Test
    fun closedFormAtOneAndThreeTimeConstants() {
        val tau = 40.0
        val meal = MealCarbs(mealTime, 50.0, absorptionTauMinutes = tau)
        assertEquals(50.0 * 2.0 / E, CarbsOnBoard.at(mealTime + minutes(tau), listOf(meal)), tolerance)
        assertEquals(50.0 * 4.0 * exp(-3.0), CarbsOnBoard.at(mealTime + minutes(3 * tau), listOf(meal)), tolerance)
        assertEquals(0.7358, CarbsOnBoard.at(mealTime + minutes(tau), listOf(meal)) / 50.0, 1e-4)
        assertEquals(0.1991, CarbsOnBoard.at(mealTime + minutes(3 * tau), listOf(meal)) / 50.0, 1e-4)
    }

    @Test
    fun nullTauUsesFortyMinutes() {
        val defaulted = MealCarbs(mealTime, 50.0)
        val explicit = MealCarbs(mealTime, 50.0, absorptionTauMinutes = 40.0)
        val at = mealTime + minutes(75.0)
        assertEquals(CarbsOnBoard.at(at, listOf(explicit)), CarbsOnBoard.at(at, listOf(defaulted)), tolerance)
        assertEquals(
            CarbsOnBoard.appearanceRate(at, listOf(explicit)),
            CarbsOnBoard.appearanceRate(at, listOf(defaulted)),
            tolerance,
        )
    }

    @Test
    fun appearanceRateIntegratesToTheCarbs() {
        val meal = MealCarbs(mealTime, 50.0)
        val stepMinutes = 0.01
        val stepMs = 600L
        var integral = 0.0
        var previous = CarbsOnBoard.appearanceRate(mealTime, listOf(meal))
        for (k in 1..150_000) {
            val current = CarbsOnBoard.appearanceRate(mealTime + k * stepMs, listOf(meal))
            integral += (previous + current) / 2.0 * stepMinutes
            previous = current
        }
        assertEquals(50.0, integral, 1e-4)
    }

    @Test
    fun longerTauKeepsMoreOnBoard() {
        val short = MealCarbs(mealTime, 50.0, absorptionTauMinutes = 30.0)
        val long = MealCarbs(mealTime, 50.0, absorptionTauMinutes = 60.0)
        val at = mealTime + minutes(90.0)
        assertTrue(CarbsOnBoard.at(at, listOf(long)) > CarbsOnBoard.at(at, listOf(short)))
    }

    @Test
    fun mealsAreSummed() {
        val a = MealCarbs(mealTime, 30.0)
        val b = MealCarbs(mealTime + minutes(20.0), 20.0)
        val at = mealTime + minutes(60.0)
        assertEquals(
            CarbsOnBoard.at(at, listOf(a)) + CarbsOnBoard.at(at, listOf(b)),
            CarbsOnBoard.at(at, listOf(a, b)),
            tolerance,
        )
    }

    @Test
    fun tinyTauAfterTheMealGivesNoNaN() {
        val meal = MealCarbs(mealTime, 50.0, absorptionTauMinutes = 1e-300)
        val at = mealTime + minutes(1.0)
        assertEquals(0.0, CarbsOnBoard.at(at, listOf(meal)), tolerance)
        assertEquals(0.0, CarbsOnBoard.appearanceRate(at, listOf(meal)), tolerance)
    }

    /** Version 1 as it was before T08.29, the reference for "lag 0 gives exactly version 1". */
    private fun versionOneAt(timeMs: Long, meal: MealCarbs): Double {
        val minutes = (timeMs - meal.timeMs) / 60_000.0
        if (minutes <= 0.0) return meal.carbsGrams
        val x = minutes / (meal.absorptionTauMinutes ?: 40.0)
        return if (x > 745.0) 0.0 else meal.carbsGrams * (1.0 + x) * exp(-x)
    }

    private fun versionOneRate(timeMs: Long, meal: MealCarbs): Double {
        val minutes = (timeMs - meal.timeMs) / 60_000.0
        if (minutes <= 0.0) return 0.0
        val tau = meal.absorptionTauMinutes ?: 40.0
        val x = minutes / tau
        return if (x > 745.0) 0.0 else meal.carbsGrams * x * exp(-x) / tau
    }

    @Test
    fun aLagOfZeroGivesExactlyVersionOne() {
        val meals = listOf(
            MealCarbs(mealTime, 50.0, 60.0, 0.0),
            MealCarbs(mealTime, 30.0),
            MealCarbs(mealTime, 9.0, 1e-3),
        )
        val offsets = listOf(-60_000L, 0L, 1L, 37_123L, 600_000L, 3_600_000L, 6_000_017L, 21_600_000L, 1L shl 40)
        for (meal in meals) {
            for (ms in offsets) {
                val at = mealTime + ms
                assertEquals(versionOneAt(at, meal), CarbsOnBoard.at(at, listOf(meal)))
                assertEquals(versionOneRate(at, meal), CarbsOnBoard.appearanceRate(at, listOf(meal)))
            }
        }
    }

    @Test
    fun duringTheLagNothingAppearsAndTheFullCarbsAreOnBoard() {
        val lagged = MealCarbs(mealTime, 40.0, 30.0, lagMinutes = 10.0)
        for (m in listOf(0.0, 5.0, 10.0)) {
            assertEquals(40.0, CarbsOnBoard.at(mealTime + minutes(m), listOf(lagged)))
            assertEquals(0.0, CarbsOnBoard.appearanceRate(mealTime + minutes(m), listOf(lagged)))
        }
        assertTrue(CarbsOnBoard.appearanceRate(mealTime + minutes(11.0), listOf(lagged)) > 0.0)
    }

    @Test
    fun theLaggedCurveIsTheUnlaggedCurveShiftedByTheLag() {
        val lagged = MealCarbs(mealTime, 40.0, 30.0, lagMinutes = 10.0)
        val plain = MealCarbs(mealTime, 40.0, 30.0)
        for (m in listOf(1.0, 25.0, 60.0, 200.0)) {
            val shifted = mealTime + minutes(m + 10.0)
            val unshifted = mealTime + minutes(m)
            assertEquals(CarbsOnBoard.at(unshifted, listOf(plain)), CarbsOnBoard.at(shifted, listOf(lagged)), 1e-9)
            assertEquals(
                CarbsOnBoard.appearanceRate(unshifted, listOf(plain)),
                CarbsOnBoard.appearanceRate(shifted, listOf(lagged)),
                1e-9,
            )
        }
    }
}
