package com.ddiary.domain.meal

object EmptyFoodDefaultsSource : FoodDefaultsSource {
    override fun lookup(query: String): List<FoodDefaultItem> = emptyList()
    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? = null
}
