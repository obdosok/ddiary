package com.ddiary.forecast

import com.ddiary.model.MealCarbs

/**
 * One meal as model input: its carb [parts] from the model's `MealAbsorption` (spec 0011 Behavior 12) and the whole
 * meal's [fatProteinKcal], which the slow-meal rule of spec 0012 rules 6 and 10 also reads.
 */
data class ForecastMeal(val timeMs: Long, val parts: List<MealCarbs>, val fatProteinKcal: Double) {
    init {
        require(parts.all { it.timeMs == timeMs }) { "every part starts at the meal time" }
        require(fatProteinKcal.isFinite() && fatProteinKcal >= 0.0) { "fatProteinKcal must be finite and not negative" }
    }

    val carbsGrams: Double
        get() = parts.sumOf { it.carbsGrams }
}
