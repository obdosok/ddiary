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
        assertEquals(ModelVersion("carb-absorption-hovorka", 1), CarbsOnBoard.version)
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
}
