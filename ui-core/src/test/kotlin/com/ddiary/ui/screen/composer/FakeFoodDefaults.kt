package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.domain.meal.PortionConversion

internal class FakeFoodDefaults(private val items: List<FoodDefaultItem>) : FoodDefaultsSource {
    override fun lookup(query: String): List<FoodDefaultItem> =
        if (query.isEmpty()) {
            emptyList()
        } else {
            items.filter { item -> listOfNotNull(item.name, item.nameRu).any { it.lowercase().contains(query) } }
        }

    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? = null
}

internal fun libraryBread(): FoodDefaultItem = FoodDefaultItem(
    name = "Bread",
    naturalUnit = NaturalUnit.SLICE,
    unitGrams = 35.0,
    carbsPerUnitGrams = 16.0,
    proteinPerUnitGrams = 3.0,
    fatPerUnitGrams = 1.0,
    source = "library",
    texture = MealTexture.SOFT,
)

internal fun libraryRice(): FoodDefaultItem = FoodDefaultItem(
    name = "Rice",
    naturalUnit = NaturalUnit.G,
    unitGrams = 1.0,
    carbsPerUnitGrams = 0.28,
    proteinPerUnitGrams = 0.027,
    fatPerUnitGrams = 0.003,
    source = "library",
    texture = MealTexture.SOFT,
)

/** A past meal with a 1/3-unit component, so any copy through rounded text would drift. */
internal fun pastMeal(
    id: String = "past-1",
    text: String = "Porridge with oats",
    portionFactor: Double = 1.5,
    atMs: Long = epochMs(2026, 12, 13, 8, 0),
): MealReading = MealReading(
    id = id,
    meal = MealRecord(
        text = text,
        components = listOf(thirdsComponent().copy(macroSource = MacroSource.HISTORY)),
        portionFactor = portionFactor,
        duration = MealDuration.ABOUT_15,
    ),
    eventTime = EventTime(atMs, utcOffsetSeconds = 0),
    externalId = null,
    updatedAtMs = atMs,
)

internal fun historyOats(): MealComponent = oatsComponent().copy(
    macroSource = MacroSource.HISTORY,
    texture = MealTexture.SOLID,
)
