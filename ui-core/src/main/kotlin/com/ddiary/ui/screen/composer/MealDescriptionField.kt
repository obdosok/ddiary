package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

/** The description field with its suggestions; a list for another query than the typed one stays hidden. */
@Composable
internal fun mealDescriptionField(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    Column {
        OutlinedTextField(
            value = state.description,
            onValueChange = controller::onDescriptionChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            label = { Text(text = stringResource(R.string.meal_description_label)) },
            placeholder = { Text(text = stringResource(R.string.meal_description_hint)) },
            maxLines = 3,
        )
        val suggestions = state.suggestions
        if (!suggestions.isEmpty && suggestions.query == state.description.trim()) {
            mealSuggestionRows(suggestions, enabled, controller)
        }
    }
}
