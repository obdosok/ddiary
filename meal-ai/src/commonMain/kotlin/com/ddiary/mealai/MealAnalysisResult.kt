package com.ddiary.mealai

import com.ddiary.domain.meal.MealDraft

sealed interface MealAnalysisResult {
    data class Success(
        val draft: MealDraft,
        val confidence: MealConfidence,
        val metadata: MealAnalysisMetadata,
    ) : MealAnalysisResult

    data class Failure(val error: MealAiError) : MealAnalysisResult
}
