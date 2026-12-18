package com.ddiary.mealai

data class MealAnalysisCacheEntry(
    val createdAtMs: Long,
    val hash: String,
    val mode: MealAnalysisMode,
    val inputText: String,
    val photoFileRef: String?,
    val responseJson: String,
    val providerHost: String,
    val model: String,
    val savedMealId: String? = null,
)
