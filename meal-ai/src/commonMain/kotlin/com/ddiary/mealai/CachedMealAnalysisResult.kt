package com.ddiary.mealai

/** A meal analysis with the request hash the cache keys it by, so a later Save can mark the request saved. */
data class CachedMealAnalysisResult(val result: MealAnalysisResult, val requestHash: String)
