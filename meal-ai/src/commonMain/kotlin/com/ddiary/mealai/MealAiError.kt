package com.ddiary.mealai

sealed interface MealAiError {
    data class ContractViolation(val reason: String) : MealAiError
    data class DosingAdviceRejected(val reason: String) : MealAiError
    data object Refusal : MealAiError
    data object Truncated : MealAiError
    data object ToolLoopLimitExceeded : MealAiError
    data object CallBudgetExceeded : MealAiError
    data class TransportFailure(val statusCode: Int?, val reason: String) : MealAiError
}
