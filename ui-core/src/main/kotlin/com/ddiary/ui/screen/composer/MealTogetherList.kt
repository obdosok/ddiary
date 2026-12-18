package com.ddiary.ui.screen.composer

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.Favourite
import com.ddiary.ui.R

private const val MAX_ROWS = 3

/**
 * "Usually together with ..." under "Add more" in the summary state (UI spec 0003 section 2a): up to three names
 * that often came with the added ones, in the Repeat row style. Returns false when there are none, so the caller
 * shows the Repeat list instead.
 */
@Composable
internal fun mealTogetherList(state: MealFormUiState, controller: MealFormController, enabled: Boolean): Boolean {
    val addedKeys = state.components.map { Favourite.nameKey(it.nameText) }.toSet()
    val rows = state.together.filter { Favourite.nameKey(it.name) !in addedKeys }.take(MAX_ROWS)
    if (rows.isEmpty()) return false
    val formatter = rememberMealFormatter()
    val names = state.components.map { it.nameText.trim() }.filter { it.isNotEmpty() }
        .joinToString(stringResource(R.string.meal_together_join))
    formGroup(caption = stringResource(R.string.meal_together_label, names), singleLineCaption = true) {
        rows.forEachIndexed { index, row ->
            if (index > 0) groupDivider()
            val component = row.component
            suggestionRow(
                content = SuggestionRowContent(
                    title = row.name,
                    subtitle = LocalContext.current.resources
                        .getQuantityString(R.plurals.meal_together_count, row.count, row.count),
                    trailing = component.carbsGramsPerUnit?.let {
                        stringResource(R.string.meal_recent_carbs, formatter.formatWhole(it * component.unitCount))
                    },
                ),
                enabled = enabled,
                onClick = { controller.onTogetherPicked(row) },
            )
        }
    }
    return true
}
