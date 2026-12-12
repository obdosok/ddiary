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

data class PortionConversion(
    val food: String,
    val unit: NaturalUnit,
    val gramsPerUnit: Double,
    val source: String,
)

/**
 * Read-only port supplying sourced food defaults and portion conversions (see docs/specs/0002-meal-ai.md).
 * Exposes zero diary, glucose, or PII data; no hardcoded food tables live in Kotlin main code.
 */
interface FoodDefaultsSource {
    fun lookup(query: String): List<FoodDefaultItem>
    fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion?
}

object EmptyFoodDefaultsSource : FoodDefaultsSource {
    override fun lookup(query: String): List<FoodDefaultItem> = emptyList()
    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? = null
}
