package com.ddiary.domain.meal

/** Meal macronutrients (grams) with deterministic calorie math (see docs/spec.md#32-meals-level-a). */
data class Macronutrients(
    val carbsGrams: Double,
    val proteinGrams: Double,
    val fatGrams: Double,
) {
    init {
        require(carbsGrams.isFinite() && carbsGrams >= 0.0) {
            "Carbs must be non-negative and finite, got $carbsGrams"
        }
        require(proteinGrams.isFinite() && proteinGrams >= 0.0) {
            "Protein must be non-negative and finite, got $proteinGrams"
        }
        require(fatGrams.isFinite() && fatGrams >= 0.0) {
            "Fat must be non-negative and finite, got $fatGrams"
        }
    }

    val kcal: Double
        get() = carbsGrams * KCAL_PER_GRAM_CARBS +
            proteinGrams * KCAL_PER_GRAM_PROTEIN +
            fatGrams * KCAL_PER_GRAM_FAT

    companion object {
        const val KCAL_PER_GRAM_CARBS: Double = 4.0
        const val KCAL_PER_GRAM_PROTEIN: Double = 4.0
        const val KCAL_PER_GRAM_FAT: Double = 9.0
    }
}
