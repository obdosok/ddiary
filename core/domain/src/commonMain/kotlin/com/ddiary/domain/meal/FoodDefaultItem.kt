package com.ddiary.domain.meal

data class FoodDefaultItem(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitGrams: Double,
    val carbsPerUnitGrams: Double,
    val proteinPerUnitGrams: Double,
    val fatPerUnitGrams: Double,
    val source: String,
)
