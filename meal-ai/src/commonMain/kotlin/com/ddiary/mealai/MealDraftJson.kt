package com.ddiary.mealai

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDraft
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The app's own JSON of a validated draft (docs/specs/0002-meal-ai.md, `MealAnalysisCache`). It uses the
 * meal schema's field names, so a cached draft is read back through [MealDraftValidator] again.
 */
internal object MealDraftJson {
    fun encode(draft: MealDraft, confidence: MealConfidence): String = JsonObject(
        mapOf(
            "dish_name" to JsonPrimitive(draft.name.orEmpty()),
            "components" to componentsArray(draft.components),
            "confidence" to JsonPrimitive(confidence.name.lowercase()),
            "notes" to JsonPrimitive(draft.notes),
        ),
    ).toString()

    /** The components alone, the stable text a refinement request hashes as its previous draft. */
    fun encodeComponents(components: List<MealComponent>): String = componentsArray(components).toString()

    private fun totalGrams(component: MealComponent): JsonElement =
        component.gramsPerUnit?.let { JsonPrimitive(it * component.unitCount) } ?: JsonNull

    private fun sugarsPerUnit(component: MealComponent): JsonElement =
        component.sugarsShare?.let { JsonPrimitive(it * component.macrosPerUnit.carbsGrams) } ?: JsonNull

    private fun componentsArray(components: List<MealComponent>) = JsonArray(
        components.map { component ->
            JsonObject(
                mapOf(
                    "name" to JsonPrimitive(component.name),
                    "is_dish" to JsonPrimitive(component.isDish),
                    "natural_unit" to JsonPrimitive(component.naturalUnit.code),
                    "unit_count" to JsonPrimitive(component.unitCount),
                    "carbs_per_unit_g" to JsonPrimitive(component.macrosPerUnit.carbsGrams),
                    "protein_per_unit_g" to JsonPrimitive(component.macrosPerUnit.proteinGrams),
                    "fat_per_unit_g" to JsonPrimitive(component.macrosPerUnit.fatGrams),
                    "total_grams" to totalGrams(component),
                    "texture" to JsonPrimitive(component.texture?.code ?: "unknown"),
                    "sugars_per_unit_g" to sugarsPerUnit(component),
                ),
            )
        },
    )
}
