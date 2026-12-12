package com.ddiary.mealai

/** Telemetry metadata containing zero prompt/response text, health data, or secrets. */
data class MealAnalysisMetadata(
    val model: String?,
    val latencyMs: Long,
    val inputTokens: Int?,
    val outputTokens: Int?,
)
