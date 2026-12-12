package com.ddiary.domain.meal

/**
 * Read-only port supplying sourced food defaults and portion conversions (see docs/specs/0002-meal-ai.md).
 * Exposes zero diary, glucose, or PII data; no hardcoded food tables live in Kotlin main code.
 */
interface FoodDefaultsSource {
    fun lookup(query: String): List<FoodDefaultItem>
    fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion?
}
