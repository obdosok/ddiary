package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryTypography

private val SUGARS_FIELD_WIDTH = 72.dp

/** "Of which sugars" under the three macros, typed on the same basis as Carbs; empty means unknown (T04.60). */
@Composable
internal fun mealSugarsGroup(
    draft: MealComponentDraft,
    error: MealValidationError?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val label = stringResource(R.string.meal_sugars_caption)
    val errorText = error?.let { mealErrorMessage(it, rememberMealFormatter()) }.orEmpty()
    formGroup(caption = null) {
        groupRow {
            Text(text = label, style = typography.body, modifier = Modifier.weight(1f))
            mealCompactNumberField(
                value = draft.sugarsText,
                onValueChange = { controller.onComponentSugarsChanged(draft.key, it) },
                enabled = enabled,
                isError = error != null,
                modifier = Modifier
                    .width(SUGARS_FIELD_WIDTH)
                    .semantics {
                        contentDescription = label
                        if (errorText.isNotEmpty()) error(errorText)
                    },
            )
            Text(text = stringResource(R.string.meal_unit_g), style = typography.body)
        }
    }
}
