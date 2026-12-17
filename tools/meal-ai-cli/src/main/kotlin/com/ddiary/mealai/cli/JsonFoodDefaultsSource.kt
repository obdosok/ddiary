package com.ddiary.mealai.cli

import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.domain.meal.PortionConversion
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Loads sourced food defaults from the CLI JSON resource file (see docs/specs/0002-meal-ai.md). */
class JsonFoodDefaultsSource(
    private val records: List<Record>,
) : FoodDefaultsSource {

    override fun lookup(query: String): List<FoodDefaultItem> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return records
            .filter { record ->
                record.item.name.lowercase().contains(normalized) ||
                    record.aliases.any { alias -> alias.contains(normalized) || normalized.contains(alias) }
            }
            .map { it.item }
    }

    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? {
        val normalized = food.trim().lowercase()
        val match = records.firstOrNull { record ->
            record.item.naturalUnit == unit &&
                (
                    record.item.name.lowercase().contains(normalized) ||
                        record.aliases.any { alias -> normalized.contains(alias) || alias.contains(normalized) }
                    )
        }
        return match?.let {
            PortionConversion(
                food = it.item.name,
                unit = it.item.naturalUnit,
                gramsPerUnit = it.item.unitGrams,
                source = it.item.source,
            )
        }
    }

    data class Record(
        val item: FoodDefaultItem,
        val aliases: List<String>,
    )

    companion object {
        private const val RESOURCE_NAME = "/food-defaults.json"
        private val json = Json { ignoreUnknownKeys = false }

        fun fromClasspath(): JsonFoodDefaultsSource {
            val stream = requireNotNull(JsonFoodDefaultsSource::class.java.getResourceAsStream(RESOURCE_NAME)) {
                "Missing CLI resource $RESOURCE_NAME"
            }
            val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(raw)
        }

        fun parse(rawJson: String): JsonFoodDefaultsSource {
            val dto = json.decodeFromString<FoodDefaultsFileDto>(rawJson)
            val records = dto.entries.map { entry ->
                val unit = NaturalUnit.fromCode(entry.naturalUnit).takeIf { it.isBuiltIn }
                requireNotNull(unit) {
                    "Unknown natural_unit '${entry.naturalUnit}' for '${entry.name}'"
                }
                require(entry.source.isNotBlank()) { "Every food default entry must cite a source" }
                Record(
                    item = FoodDefaultItem(
                        name = entry.name,
                        naturalUnit = unit,
                        unitGrams = entry.unitGrams,
                        carbsPerUnitGrams = entry.carbsPerUnitG,
                        proteinPerUnitGrams = entry.proteinPerUnitG,
                        fatPerUnitGrams = entry.fatPerUnitG,
                        source = entry.source,
                        texture = entry.texture?.let(MealTexture::fromCode),
                        smallGrams = entry.smallGrams,
                        largeGrams = entry.largeGrams,
                        nameRu = entry.nameRu,
                    ),
                    aliases = entry.aliases.map { it.lowercase() },
                )
            }
            return JsonFoodDefaultsSource(records)
        }
    }

    @Serializable
    private data class FoodDefaultsFileDto(
        val entries: List<FoodDefaultEntryDto>,
    )

    @Serializable
    private data class FoodDefaultEntryDto(
        val name: String,
        val aliases: List<String> = emptyList(),
        @SerialName("natural_unit") val naturalUnit: String,
        @SerialName("unit_grams") val unitGrams: Double,
        @SerialName("carbs_per_unit_g") val carbsPerUnitG: Double,
        @SerialName("protein_per_unit_g") val proteinPerUnitG: Double,
        @SerialName("fat_per_unit_g") val fatPerUnitG: Double,
        val source: String,
        val texture: String? = null,
        @SerialName("small_grams") val smallGrams: Double? = null,
        @SerialName("large_grams") val largeGrams: Double? = null,
        @SerialName("name_ru") val nameRu: String? = null,
    )
}
