package com.ddiary.model

import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/**
 * The one [CarbAppearance] of a set of stored meals with the per-meal [timings], built by [GastricEmptying]
 * (spec 0011 Behavior 11 and 14, docs/specs/0011-model.md). The snapshot and the backtest CLI share it.
 */
class MealTimeline private constructor(val appearance: CarbAppearance, val timings: List<MealTiming>) {
    companion object {
        private const val KCAL_PER_G_FAT = 9.0
        private const val KCAL_PER_G_PROTEIN = 4.0

        /** Meals without carbs are no input (spec 0012 rule 4); [endMs] must not be before the first meal. */
        fun of(meals: List<TimedMeal>, glucose: List<GlucosePoint>, endMs: Long): MealTimeline {
            val samples = glucose.map {
                GlucoseSample(it.timeMs, 0, GlucoseValue.fromMgDl(it.mgDl), GlucosePlausibilityStatus.OK)
            }
            val inputs = meals.sortedBy { it.timeMs }
                .map { GastricEmptying.inputOf(it.timeMs, it.meal, GlucoseAtMeal.of(it.timeMs, samples)) }
                .filter { input -> input.components.sumOf { it.carbsGrams } > 0.0 }
            val appearance = GastricEmptying.appearanceOf(inputs, endMs)
            val timings = inputs.mapIndexed { index, input ->
                MealTiming(input.timeMs, fatProteinKcal(input), appearance.halfAbsorbedAtMs[index])
            }
            return MealTimeline(appearance, timings)
        }

        private fun fatProteinKcal(meal: AbsorptionMeal): Double =
            meal.components.sumOf { it.fatGrams * KCAL_PER_G_FAT + it.proteinGrams * KCAL_PER_G_PROTEIN }
    }
}
