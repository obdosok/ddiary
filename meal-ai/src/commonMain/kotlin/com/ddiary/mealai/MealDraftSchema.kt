package com.ddiary.mealai

import com.ddiary.llm.LlmResponseSchema

/**
 * Strict-mode JSON Schema for `MealVisionAnalyzer` structured output
 * (see docs/specs/0002-meal-ai.md and docs/adr/0006-openai-compat-llm-adapter.md).
 */
internal object MealDraftSchema {
    val responseSchema: LlmResponseSchema = LlmResponseSchema(
        name = "meal_draft",
        jsonSchema = """
            {
              "type": "object",
              "properties": {
                "dish_name": { "type": "string" },
                "components": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "name": { "type": "string" },
                      "is_dish": { "type": "boolean" },
                      "natural_unit": {
                        "type": "string",
                        "enum": ["g", "ml", "tsp", "tbsp", "cup", "piece", "slice", "bowl", "portion"]
                      },
                      "unit_count": { "type": "number" },
                      "carbs_per_unit_g": { "type": "number" },
                      "protein_per_unit_g": { "type": "number" },
                      "fat_per_unit_g": { "type": "number" },
                      "total_grams": { "type": ["number", "null"] },
                      "texture": { "type": "string", "enum": ["liquid", "soft", "solid", "unknown"] },
                      "sugars_per_unit_g": { "type": ["number", "null"] }
                    },
                    "required": [
                      "name",
                      "is_dish",
                      "natural_unit",
                      "unit_count",
                      "carbs_per_unit_g",
                      "protein_per_unit_g",
                      "fat_per_unit_g",
                      "total_grams",
                      "texture",
                      "sugars_per_unit_g"
                    ],
                    "additionalProperties": false
                  }
                },
                "confidence": { "type": "string", "enum": ["high", "medium", "low"] },
                "notes": {
                  "type": "string",
                  "description": "Short statement of estimation assumptions (max 200 characters)."
                }
              },
              "required": ["dish_name", "components", "confidence", "notes"],
              "additionalProperties": false
            }
        """.trimIndent(),
    )
}
