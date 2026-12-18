package com.ddiary.ui.screen.composer

import com.ddiary.mealai.MealAnalysisInput

/**
 * The analyze call `:ui-core` sees (T04.32); the apps implement it over the provider client, `MealVisionAnalyzer` and
 * the request cache, so this module stays free of the HTTP client and the key store. The input type has no field for
 * glucose, insulin or profile data (spec 7.4).
 */
interface MealAiAnalysis {
    suspend fun analyze(input: MealAnalysisInput): MealAiResponse

    /** Links the cached request with [requestHash] to the saved meal [mealId]. */
    suspend fun markSaved(requestHash: String, mealId: String)
}
