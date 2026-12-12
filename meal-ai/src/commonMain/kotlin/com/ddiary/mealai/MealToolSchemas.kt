package com.ddiary.mealai

/** Strict-mode-safe JSON Schemas for allowlisted read-only meal tools (see docs/specs/0002-meal-ai.md). */
internal object MealToolSchemas {
    val LOOKUP_SCHEMA: String = """
        {"type":"object","properties":{"query":{"type":"string"}},
        "required":["query"],"additionalProperties":false}
    """.trimIndent().replace("\n", "")

    val CONVERT_SCHEMA: String = """
        {"type":"object","properties":{"food":{"type":"string"},
        "amount":{"type":"number"},"unit":{"type":"string",
        "enum":["g","ml","tsp","tbsp","cup","piece","slice","bowl"]}},
        "required":["food","amount","unit"],"additionalProperties":false}
    """.trimIndent().replace("\n", "")
}
