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
)
