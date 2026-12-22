package com.ddiary.model

import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.Macronutrients

/**
 * The one [CarbAppearance] of a set of stored meals with the per-meal [timings], built by [GastricEmptying]
 * (spec 0011 Behavior 11 and 14, docs/specs/0011-model.md). The snapshot and the backtest CLI share it.
 */
class MealTimeline private constructor(val appearance: CarbAppearance, val timings: List<MealTiming>) {
    companion object {
        /**
         * A meal with carbs has a [MealTiming]; a meal without carbs has none (spec 0012 rule 4) but its fat and
         * protein join the stomach pool (spec 0011 Behavior 14); a meal with neither is dropped.
         * [endMs] must not be before the first meal; [coefficients] are the personal R, R_L and L.
         */
        fun of(
            meals: List<TimedMeal>,
            glucose: List<GlucosePoint>,
            endMs: Long,
            coefficients: GastricEmptyingCoefficients = GastricEmptyingCoefficients.PRIORS,
        ): MealTimeline {
            val samples = glucose.map {
                GlucoseSample(it.timeMs, 0, GlucoseValue.fromMgDl(it.mgDl), GlucosePlausibilityStatus.OK)
            }
            val inputs = meals.sortedBy { it.timeMs }
                .map { GastricEmptying.inputOf(it.timeMs, it.meal, GlucoseAtMeal.of(it.timeMs, samples)) }
                .filter { input -> input.components.any { it.carbsGrams + it.fatGrams + it.proteinGrams > 0.0 } }
            val appearance = GastricEmptying.appearanceOf(inputs, endMs, coefficients)
            val timings = inputs.mapIndexedNotNull { index, input ->
                if (input.components.sumOf { it.carbsGrams } > 0.0) {
                    MealTiming(input.timeMs, fatProteinKcal(input), appearance.halfAbsorbedAtMs[index])
                } else {
                    null
                }
            }
            return MealTimeline(appearance, timings)
        }

        private fun fatProteinKcal(meal: AbsorptionMeal): Double = meal.components.sumOf {
            it.fatGrams * Macronutrients.KCAL_PER_GRAM_FAT + it.proteinGrams * Macronutrients.KCAL_PER_GRAM_PROTEIN
        }
    }
}
