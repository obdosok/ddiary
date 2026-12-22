package com.ddiary.forecast.cli

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.model.TimedMeal

/**
 * A logged meal; a null [fatGrams] or [proteinGrams] means unknown and counts as 0. When [components] are given,
 * they are the meal for the absorption model; otherwise the row's totals are one component of unknown texture.
 */
data class MealRow(
    val timeMs: Long,
    val carbsGrams: Double,
    val fatGrams: Double?,
    val proteinGrams: Double?,
    val components: List<MealComponent> = emptyList(),
) {
    /** The meal as the model's snapshot service reads it: the components, else one component of the row's totals. */
    fun timedMeal(): TimedMeal {
        val record = if (components.isEmpty()) {
            MealRecord(
                text = "row",
                components = emptyList(),
                reportedCarbsGrams = carbsGrams,
                reportedProteinGrams = proteinGrams ?: 0.0,
                reportedFatGrams = fatGrams ?: 0.0,
            )
        } else {
            MealRecord(text = "row", components = components)
        }
        return TimedMeal(timeMs, record)
    }
}
