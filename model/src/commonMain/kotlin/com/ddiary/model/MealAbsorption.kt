package com.ddiary.model

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture

/**
 * The meal absorption policy `meal-absorption-v2` (spec 0011 Behavior 12, docs/specs/0011-model.md; spec 6.5):
 * each component with carbs is one [MealCarbs] part with `tau = (T_g + (1 - s) * D_g) * S` and its texture's lag,
 * where `S` is the smooth shift of the whole meal's fat and protein kcal. It sets timing only, never grams. Pure.
 */
object MealAbsorption {
    val version: ModelVersion = ModelVersion("meal-absorption", 2)

    // evidence `hypothesis`: gastric stage of LIQUID, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val LIQUID_GASTRIC_MINUTES = 15.0

    // evidence `hypothesis`: lag of LIQUID, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val LIQUID_LAG_MINUTES = 3.0

    // evidence `hypothesis`: gastric stage of SOFT, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val SOFT_GASTRIC_MINUTES = 25.0

    // evidence `hypothesis`: lag of SOFT, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val SOFT_LAG_MINUTES = 10.0

    // evidence `hypothesis`: gastric stage of SOLID, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val SOLID_GASTRIC_MINUTES = 20.0

    // evidence `hypothesis`: lag of SOLID, spec 0011 Behavior 12 (docs/specs/0011-model.md).
    private const val SOLID_LAG_MINUTES = 30.0

    // evidence `hypothesis`: digestion stage D_g of carbs that are not free sugars, spec 0011 Behavior 12.
    private const val DIGESTION_MINUTES = 25.0

    // evidence `hypothesis`: tau of a part of unknown texture before the shift, spec 0011 Behavior 12.
    private const val UNKNOWN_TEXTURE_TAU_MINUTES = 60.0

    // evidence `hypothesis`: growth of the shift S (saturates at 1 + 1.5 = 2.5), spec 0011 Behavior 12.
    private const val SHIFT_GAIN = 1.5

    // evidence `hypothesis`: fat-protein kcal at half the shift's growth, spec 0011 Behavior 12.
    private const val SHIFT_HALF_KCAL = 200.0

    /** The parts of [meal] eaten at [timeMs]; a meal with source-reported carbs is one part of its totals. */
    fun partsOf(timeMs: Long, meal: MealRecord): List<MealCarbs> = partsOf(timeMs, componentsOf(meal), totalsOf(meal))

    /**
     * The parts of a meal at [timeMs]: one per component with carbs, or, with no [components], one part of unknown
     * texture with the carbs of [totals]. [totals] are the whole meal's macros; their fat and protein set the shift.
     */
    fun partsOf(timeMs: Long, components: List<MealComponent>, totals: Macronutrients): List<MealCarbs> {
        val shift = shiftOf(fatProteinKcal(totals))
        if (components.isEmpty()) {
            return listOfNotNull(unknownTexturePart(timeMs, totals.carbsGrams, shift))
        }
        return components.mapNotNull { component ->
            val carbs = component.totalMacros.carbsGrams
            val texture = component.texture
            when {
                carbs <= 0.0 -> null
                texture == null -> unknownTexturePart(timeMs, carbs, shift)
                else -> {
                    val sugarsShare = component.sugarsShare ?: 0.0
                    val tau = (gastricMinutes(texture) + (1.0 - sugarsShare) * DIGESTION_MINUTES) * shift
                    MealCarbs(timeMs, carbs, tau, lagMinutes(texture))
                }
            }
        }
    }

    /** The whole meal's fat and protein kcal, the input of the shift and of the forecast's slow-meal rule. */
    fun fatProteinKcal(meal: MealRecord): Double = fatProteinKcal(totalsOf(meal))

    fun fatProteinKcal(totals: Macronutrients): Double =
        Macronutrients.KCAL_PER_GRAM_FAT * totals.fatGrams + Macronutrients.KCAL_PER_GRAM_PROTEIN * totals.proteinGrams

    private fun unknownTexturePart(timeMs: Long, carbs: Double, shift: Double): MealCarbs? =
        if (carbs > 0.0) MealCarbs(timeMs, carbs, UNKNOWN_TEXTURE_TAU_MINUTES * shift, 0.0) else null

    private fun shiftOf(fatProteinKcal: Double): Double =
        1.0 + SHIFT_GAIN * fatProteinKcal / (fatProteinKcal + SHIFT_HALF_KCAL)

    // Source-reported carbs win over components in `MealRecord.carbsGrams`, so the parts follow the same grams.
    private fun componentsOf(meal: MealRecord): List<MealComponent> =
        if (meal.reportedCarbsGrams != null) emptyList() else meal.components.map { it.scale(meal.portionFactor) }

    private fun totalsOf(meal: MealRecord): Macronutrients {
        val components = meal.totalMacros
        return Macronutrients(
            carbsGrams = meal.carbsGrams ?: 0.0,
            proteinGrams = meal.reportedProteinGrams ?: components.proteinGrams,
            fatGrams = meal.reportedFatGrams ?: components.fatGrams,
        )
    }

    private fun gastricMinutes(texture: MealTexture): Double = when (texture) {
        MealTexture.LIQUID -> LIQUID_GASTRIC_MINUTES
        MealTexture.SOFT -> SOFT_GASTRIC_MINUTES
        MealTexture.SOLID -> SOLID_GASTRIC_MINUTES
    }

    private fun lagMinutes(texture: MealTexture): Double = when (texture) {
        MealTexture.LIQUID -> LIQUID_LAG_MINUTES
        MealTexture.SOFT -> SOFT_LAG_MINUTES
        MealTexture.SOLID -> SOLID_LAG_MINUTES
    }
}
