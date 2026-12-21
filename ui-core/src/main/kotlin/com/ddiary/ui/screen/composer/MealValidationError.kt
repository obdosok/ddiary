package com.ddiary.ui.screen.composer

sealed interface MealValidationError {
    data object NameRequired : MealValidationError

    data object NotANumber : MealValidationError

    data object NotPositive : MealValidationError

    data object Negative : MealValidationError

    data object SugarsAboveCarbs : MealValidationError

    data class OverWeight(val limitGrams: Double) : MealValidationError
}
