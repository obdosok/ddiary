package com.ddiary.mealai

sealed interface MealAnalysisEvent {
    data class ToolStart(
        val callId: String,
        val toolName: String,
        val argumentsJson: String,
    ) : MealAnalysisEvent

    data class ToolResult(
        val callId: String,
        val toolName: String,
        val output: String,
        val isError: Boolean,
    ) : MealAnalysisEvent

    data class Delta(val text: String) : MealAnalysisEvent

    data class ValidationRetry(
        val attempt: Int,
        val reason: String,
    ) : MealAnalysisEvent

    data class Completed(val result: MealAnalysisResult) : MealAnalysisEvent
}
