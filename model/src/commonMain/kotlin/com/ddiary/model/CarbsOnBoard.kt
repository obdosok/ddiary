package com.ddiary.model

import kotlin.math.exp

/**
 * Carbs on board and the gut appearance rate of the Hovorka model (spec 0011 Behavior 10, research 0010 S1).
 * Times are epoch milliseconds; the curve works in minutes after each part's meal time plus its lag.
 */
object CarbsOnBoard {
    val version: ModelVersion = ModelVersion("carb-absorption-hovorka", 2)

    private const val DEFAULT_ABSORPTION_TAU_MINUTES = 40.0
    private const val MS_PER_MINUTE = 60_000.0

    // exp(-745) underflows to 0; past this the exponential term is 0 and x * exp(-x) would be Infinity * 0.
    private const val NEGLIGIBLE_EXPONENT = 745.0

    /** Grams still to be absorbed at [timeMs]; the full carbs at or before each part's start. */
    fun at(timeMs: Long, meals: List<MealCarbs>): Double = meals.sumOf { meal ->
        val minutes = minutesAfterMeal(timeMs, meal)
        if (minutes <= 0.0) {
            meal.carbsGrams
        } else {
            val x = minutes / tauOf(meal)
            if (x > NEGLIGIBLE_EXPONENT) 0.0 else meal.carbsGrams * (1.0 + x) * exp(-x)
        }
    }

    /** Grams per minute appearing from the gut at [timeMs]; 0 at or before each part's start. */
    fun appearanceRate(timeMs: Long, meals: List<MealCarbs>): Double = meals.sumOf { meal ->
        val minutes = minutesAfterMeal(timeMs, meal)
        if (minutes <= 0.0) {
            0.0
        } else {
            val tau = tauOf(meal)
            val x = minutes / tau
            if (x > NEGLIGIBLE_EXPONENT) 0.0 else meal.carbsGrams * x * exp(-x) / tau
        }
    }

    // A lag of 0 subtracts 0.0, which leaves every value bit for bit as version 1 (spec 0011 Behavior 10).
    private fun minutesAfterMeal(timeMs: Long, meal: MealCarbs): Double =
        (timeMs - meal.timeMs) / MS_PER_MINUTE - meal.lagMinutes

    private fun tauOf(meal: MealCarbs): Double = meal.absorptionTauMinutes ?: DEFAULT_ABSORPTION_TAU_MINUTES
}
