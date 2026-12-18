package com.ddiary.ui.screen.composer

import com.ddiary.mealai.MealAnalysisResult

sealed interface MealAiResponse {
    /** [providerName] names the provider in error messages; it never carries the key or a URL path. */
    data class Done(
        val result: MealAnalysisResult,
        val requestHash: String,
        val providerName: String,
    ) : MealAiResponse

    /** The settings or key changed since the availability check, so no client could be built. */
    data object NotReady : MealAiResponse
}
