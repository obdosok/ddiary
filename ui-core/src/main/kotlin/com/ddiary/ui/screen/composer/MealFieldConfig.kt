package com.ddiary.ui.screen.composer

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign

/** Text, line count, keyboard and look (flat: no outline, a focus ring only) of a [mealCompactField]. */
internal data class MealFieldConfig(
    val placeholder: String? = null,
    val isError: Boolean = false,
    val maxLines: Int = 1,
    val textAlign: TextAlign = TextAlign.Start,
    val flat: Boolean = false,
    val keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    val keyboardActions: KeyboardActions = KeyboardActions.Default,
)
