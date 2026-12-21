package com.ddiary.ui.screen.composer

data class MealComponentErrors(
    val name: MealValidationError? = null,
    val count: MealValidationError? = null,
    val carbs: MealValidationError? = null,
    val protein: MealValidationError? = null,
    val fat: MealValidationError? = null,
    val sugars: MealValidationError? = null,
    val overWeight: MealValidationError.OverWeight? = null,
    val grams: MealValidationError? = null,
) {
    val hasErrors: Boolean
        get() = name != null || count != null || carbs != null || protein != null ||
            fat != null || sugars != null || overWeight != null || grams != null
}
