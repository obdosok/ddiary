package com.ddiary.data

import com.ddiary.data.db.Food_default
import com.ddiary.data.db.LevelADatabase
import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.domain.meal.PortionConversion

/**
 * SQLDelight adapter for [FoodDefaultsSource] (docs/specs/0003-core-data.md item 4);
 * matching runs in Kotlin with `lowercase()` so Cyrillic names and aliases fold correctly.
 */
class SqlDelightFoodDefaultsSource(
    database: LevelADatabase,
) : FoodDefaultsSource {
    private val queries = database.foodDefaultQueries

    override fun lookup(query: String): List<FoodDefaultItem> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return queries.selectAll().executeAsList()
            .map(::toEntry)
            .filter { entry -> entry.matchesQuery(normalized) }
            .map { entry -> entry.item }
    }

    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? {
        val normalized = food.trim().lowercase()
        if (normalized.isEmpty()) return null
        val match = queries.selectAll().executeAsList()
            .map(::toEntry)
            .firstOrNull { entry -> entry.item.naturalUnit == unit && entry.matchesFood(normalized) }
        return match?.let { entry ->
            PortionConversion(
                food = entry.item.name,
                unit = entry.item.naturalUnit,
                gramsPerUnit = entry.item.unitGrams,
                source = entry.item.source,
            )
        }
    }

    private fun toEntry(row: Food_default): Entry = Entry(
        item = FoodDefaultItem(
            name = row.name_en,
            naturalUnit = NaturalUnit.fromCode(row.unit_code),
            unitGrams = row.grams_per_unit,
            carbsPerUnitGrams = row.carbs_g,
            proteinPerUnitGrams = row.protein_g,
            fatPerUnitGrams = row.fat_g,
            source = row.source,
            texture = row.texture?.let(MealTexture::fromCode),
            smallGrams = row.small_grams,
            largeGrams = row.large_grams,
            nameRu = row.name_ru,
            sugarsShare = row.sugars_share,
        ),
        aliases = row.aliases
            .split('\n')
            .map { alias -> alias.trim().lowercase() }
            .filter { alias -> alias.isNotEmpty() },
    )

    private data class Entry(
        val item: FoodDefaultItem,
        val aliases: List<String>,
    ) {
        fun matchesQuery(normalizedQuery: String): Boolean =
            item.name.lowercase().contains(normalizedQuery) ||
                item.nameRu?.lowercase()?.contains(normalizedQuery) == true ||
                aliases.any { alias -> alias.contains(normalizedQuery) }

        fun matchesFood(normalizedFood: String): Boolean =
            item.name.trim().lowercase() == normalizedFood ||
                item.nameRu?.trim()?.lowercase() == normalizedFood ||
                aliases.any { alias -> alias == normalizedFood }
    }
}
