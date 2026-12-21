package com.ddiary.forecast.cli

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.forecast.ForecastMeal
import com.ddiary.model.MealAbsorption

/**
 * A logged meal; a null [fatGrams] or [proteinGrams] means unknown and counts as 0. When [components] are given,
 * they are the meal for the absorption policy and its totals are their sum; otherwise the totals are the row's.
 */
data class MealRow(
    val timeMs: Long,
    val carbsGrams: Double,
    val fatGrams: Double?,
    val proteinGrams: Double?,
    val components: List<MealComponent> = emptyList(),
) {
    /** The meal through the model's `MealAbsorption` (spec 0011 Behavior 12). */
    fun forecastMeal(): ForecastMeal {
        val totals = if (components.isEmpty()) {
            Macronutrients(carbsGrams, proteinGrams ?: 0.0, fatGrams ?: 0.0)
        } else {
            Macronutrients(
                components.sumOf { it.totalMacros.carbsGrams },
                components.sumOf { it.totalMacros.proteinGrams },
                components.sumOf { it.totalMacros.fatGrams },
            )
        }
        return ForecastMeal(
            timeMs,
            MealAbsorption.partsOf(timeMs, components, totals),
            MealAbsorption.fatProteinKcal(totals),
        )
    }
}
