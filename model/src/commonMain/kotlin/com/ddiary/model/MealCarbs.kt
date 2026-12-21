package com.ddiary.model

/**
 * One carb part of a meal for carbs on board (spec 0011 Behavior 10). A null [absorptionTauMinutes] means the
 * default of 40 min; [lagMinutes] delays the part's appearance. `MealAbsorption` (Behavior 12) sets both.
 */
data class MealCarbs(
    val timeMs: Long,
    val carbsGrams: Double,
    val absorptionTauMinutes: Double? = null,
    val lagMinutes: Double = 0.0,
) {
    init {
        require(carbsGrams.isFinite() && carbsGrams >= 0.0) { "carbsGrams must be finite and not negative" }
        require(absorptionTauMinutes == null || (absorptionTauMinutes.isFinite() && absorptionTauMinutes > 0.0)) {
            "absorptionTauMinutes must be finite and positive"
        }
        require(lagMinutes.isFinite() && lagMinutes >= 0.0) { "lagMinutes must be finite and not negative" }
    }
}
