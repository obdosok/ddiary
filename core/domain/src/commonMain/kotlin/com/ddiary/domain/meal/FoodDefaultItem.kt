package com.ddiary.domain.meal

data class FoodDefaultItem(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitGrams: Double,
    val carbsPerUnitGrams: Double,
    val proteinPerUnitGrams: Double,
    val fatPerUnitGrams: Double,
    val source: String,
    val texture: MealTexture? = null,
    val smallGrams: Double? = null,
    val largeGrams: Double? = null,
    val nameRu: String? = null,
    val sugarsShare: Double? = null,
) {
    init {
        require(sugarsShare == null || (sugarsShare.isFinite() && sugarsShare in 0.0..1.0)) {
            "Food default sugarsShare must be null or finite within 0..1, got $sugarsShare"
        }
    }
}
