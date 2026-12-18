package com.ddiary.mealai

/** The inputs that identify a repeated meal-analysis request; the API key is deliberately not one. */
data class MealRequestFingerprint(
    val mode: MealAnalysisMode,
    val text: String?,
    val refinement: MealRefinementFingerprint?,
    val photos: List<ByteArray>,
    val languageTag: String,
    val providerHost: String,
    val model: String,
)
