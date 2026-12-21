package com.ddiary.model

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

internal const val ABSORPTION_MEAL_MS = 1_000_000_000L
private const val MS_PER_MINUTE = 60_000.0
private const val SEARCH_END_MINUTES = 2_000.0
private const val SEARCH_STEPS = 60

/** One synthetic component; [fatProteinKcal] is put on it as fat (9 kcal per g). Illustrative inputs only. */
internal fun part(
    carbs: Double,
    texture: MealTexture?,
    sugarsShare: Double?,
    fatProteinKcal: Double = 0.0,
) = MealComponent(
    name = "component",
    naturalUnit = NaturalUnit.PORTION,
    unitCount = 1.0,
    macrosPerUnit = Macronutrients(carbs, proteinGrams = 0.0, fatGrams = fatProteinKcal / 9.0),
    texture = texture,
    sugarsShare = sugarsShare,
)

internal fun mealOf(vararg components: MealComponent) = MealRecord(text = "meal", components = components.toList())

internal fun partsOf(meal: MealRecord): List<MealCarbs> = MealAbsorption.partsOf(ABSORPTION_MEAL_MS, meal)

/** Minutes after the meal where the summed carbs on board fall to half the carbs (bisection). */
internal fun halfAbsorbedMinutes(parts: List<MealCarbs>): Double {
    val half = parts.sumOf { it.carbsGrams } / 2.0
    var low = 0.0
    var high = SEARCH_END_MINUTES
    repeat(SEARCH_STEPS) {
        val middle = (low + high) / 2.0
        val onBoard = CarbsOnBoard.at(ABSORPTION_MEAL_MS + (middle * MS_PER_MINUTE).toLong(), parts)
        if (onBoard > half) low = middle else high = middle
    }
    return (low + high) / 2.0
}

internal fun halfAbsorbedMinutes(meal: MealRecord): Double = halfAbsorbedMinutes(partsOf(meal))
