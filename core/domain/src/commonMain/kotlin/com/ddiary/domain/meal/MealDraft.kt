package com.ddiary.domain.meal

/**
 * Editable meal draft shared by manual entry and AI estimation (see docs/spec.md#32-meals-level-a).
 * An empty [components] list is allowed while a draft is under construction; save-time and LLM-output
 * non-empty checks belong to entry services and `:meal-ai` respectively.
 */
data class MealDraft(
    val name: String? = null,
    val components: List<MealComponent>,
    val notes: String = "",
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
) {
    init {
        require(portionFactor.isFinite() && portionFactor > 0.0) {
            "Portion factor must be finite and positive, got $portionFactor"
        }
    }

    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = components.sumOf { it.totalMacros.carbsGrams } * portionFactor,
            proteinGrams = components.sumOf { it.totalMacros.proteinGrams } * portionFactor,
            fatGrams = components.sumOf { it.totalMacros.fatGrams } * portionFactor,
        )

    fun scale(factor: Double): MealDraft {
        require(factor.isFinite() && factor > 0.0) {
            "Portion scale factor must be finite and positive, got $factor"
        }
        return copy(components = components.map { it.scale(factor) })
    }
}
