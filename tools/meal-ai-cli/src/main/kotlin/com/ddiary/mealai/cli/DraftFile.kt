package com.ddiary.mealai.cli

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/** Developer-only JSON file that carries one run's components into the next refinement run. */
internal object DraftFile {
    private val json = Json { prettyPrint = true }

    @Serializable
    internal data class Entry(
        val name: String,
        val unit: String,
        val count: Double,
        val carbsPerUnitG: Double,
        val proteinPerUnitG: Double,
        val fatPerUnitG: Double,
    )

    fun write(path: String, components: List<MealComponent>) {
        val entries = components.map {
            Entry(
                name = it.name,
                unit = it.naturalUnit.code,
                count = it.unitCount,
                carbsPerUnitG = it.macrosPerUnit.carbsGrams,
                proteinPerUnitG = it.macrosPerUnit.proteinGrams,
                fatPerUnitG = it.macrosPerUnit.fatGrams,
            )
        }
        Files.writeString(Path.of(path), json.encodeToString(entries))
    }

    fun read(path: String): List<MealComponent> =
        toComponents(json.decodeFromString<List<Entry>>(Files.readString(Path.of(path))))

    fun toComponents(entries: List<Entry>): List<MealComponent> = entries.map {
        MealComponent(
            name = it.name,
            naturalUnit = NaturalUnit.fromCode(it.unit),
            unitCount = it.count,
            macrosPerUnit = Macronutrients(it.carbsPerUnitG, it.proteinPerUnitG, it.fatPerUnitG),
        )
    }
}
