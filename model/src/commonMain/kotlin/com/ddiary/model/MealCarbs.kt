package com.ddiary.model

/**
 * One meal for carbs on board (spec 0011 Behavior 10). A null [absorptionTauMinutes] means the default of 40 min;
 * the caller maps the spec 6.5 speed class to a tau.
 */
data class MealCarbs(
    val timeMs: Long,
    val carbsGrams: Double,
    val absorptionTauMinutes: Double? = null,
) {
    init {
        require(carbsGrams.isFinite() && carbsGrams >= 0.0) { "carbsGrams must be finite and not negative" }
        require(absorptionTauMinutes == null || (absorptionTauMinutes.isFinite() && absorptionTauMinutes > 0.0)) {
            "absorptionTauMinutes must be finite and positive"
        }
    }
}
