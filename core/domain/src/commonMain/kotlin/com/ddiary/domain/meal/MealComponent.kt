package com.ddiary.domain.meal

/** Floating-point tolerance (grams) for macronutrient-vs-weight physical invariant checks. */
const val GRAMS_TOLERANCE: Double = 1e-6

/** Single component of a meal with construction-time physical invariants (see docs/spec.md#32-meals-level-a). */
data class MealComponent(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitCount: Double,
    val macrosPerUnit: Macronutrients,
    val totalGrams: Double? = null,
) {
    init {
        require(name.isNotBlank()) { "Meal component name must be non-blank" }
        require(unitCount.isFinite() && unitCount > 0.0) {
            "Meal component unitCount must be finite and positive, got $unitCount"
        }
        require(totalGrams == null || (totalGrams.isFinite() && totalGrams > 0.0)) {
            "Meal component totalGrams must be null or finite and positive, got $totalGrams"
        }

        val macrosPerUnitGrams = macrosPerUnit.carbsGrams + macrosPerUnit.proteinGrams + macrosPerUnit.fatGrams
        if (naturalUnit == NaturalUnit.G) {
            require(macrosPerUnitGrams <= MAX_MACROS_PER_GRAM + GRAMS_TOLERANCE) {
                "Per-gram macros ($macrosPerUnitGrams g) exceed $MAX_MACROS_PER_GRAM g per gram"
            }
        }
        if (totalGrams != null) {
            val totalMacroGrams = macrosPerUnitGrams * unitCount
            require(totalMacroGrams <= totalGrams + GRAMS_TOLERANCE) {
                "Total macros ($totalMacroGrams g) exceed totalGrams ($totalGrams g)"
            }
        }
    }

    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = macrosPerUnit.carbsGrams * unitCount,
            proteinGrams = macrosPerUnit.proteinGrams * unitCount,
            fatGrams = macrosPerUnit.fatGrams * unitCount,
        )

    fun scale(factor: Double): MealComponent {
        require(factor.isFinite() && factor > 0.0) {
            "Portion scale factor must be finite and positive, got $factor"
        }
        return copy(
            unitCount = unitCount * factor,
            totalGrams = totalGrams?.let { it * factor },
        )
    }

    private companion object {
        const val MAX_MACROS_PER_GRAM: Double = 1.0
    }
}
