package com.ddiary.model

/**
 * One component of a meal as the gastric emptying queue sees it (spec 0011 Behavior 14, docs/specs/0011-model.md).
 * [sugarsShare] is sugars ÷ carbs, null when unknown; [rescue] is set by the rescue detector.
 */
data class AbsorptionComponent(
    val carbsGrams: Double,
    val fatGrams: Double,
    val proteinGrams: Double,
    val liquid: Boolean,
    val sugarsShare: Double?,
    val rescue: Boolean,
) {
    init {
        require(carbsGrams.isGrams() && fatGrams.isGrams() && proteinGrams.isGrams()) {
            "Absorption grams must be finite and not negative"
        }
        require(sugarsShare == null || (sugarsShare.isFinite() && sugarsShare in 0.0..1.0)) {
            "Sugars share must be null or within 0..1, got $sugarsShare"
        }
    }

    private fun Double.isGrams(): Boolean = isFinite() && this >= 0.0
}
