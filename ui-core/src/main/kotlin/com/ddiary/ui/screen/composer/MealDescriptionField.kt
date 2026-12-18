package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

/** The description field with its suggestions; a list for another query than the typed one stays hidden. */
@Composable
internal fun mealDescriptionField(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val suggestions = state.suggestions
    val shown = !suggestions.isEmpty && suggestions.query == state.description.trim()
    Column(modifier = revealWhileFocused(if (shown) suggestions else null)) {
        mealCompactField(
            value = state.description,
            onValueChange = controller::onDescriptionChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            config = MealFieldConfig(
                label = stringResource(R.string.meal_description_label),
                placeholder = stringResource(R.string.meal_description_hint),
                maxLines = 3,
                flat = true,
            ),
        )
        if (shown) {
            mealSuggestionRows(suggestions, enabled, controller)
        }
    }
}
