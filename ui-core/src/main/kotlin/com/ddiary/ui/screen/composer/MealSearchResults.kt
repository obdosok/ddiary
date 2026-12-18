package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import java.util.Locale

/** The results group: past meals to repeat, foods to add, then "New food". A list for another query stays hidden. */
@Composable
internal fun mealSearchResults(
    search: MealSearchState,
    hasComponents: Boolean,
    controller: MealFormController,
    enabled: Boolean,
    photoCount: Int = 0,
) {
    val text = search.query.trim()
    val shown = text == search.resultsQuery
    val meals = if (shown) search.meals else emptyList()
    val foods = if (shown) search.components else emptyList()
    if (text.isEmpty() && meals.isEmpty() && foods.isEmpty()) return
    val formatter = rememberMealFormatter()
    val match = ResultMatch(formatter, highlight = text, showSource = true)
    formGroup(caption = null) {
        aiParseRow(text, photoCount, enabled, controller)
        if (meals.isNotEmpty()) {
            resultCaption(R.string.meal_search_meals_caption)
            meals.forEachIndexed { index, record ->
                if (index > 0) groupDivider()
                mealResultRow(record, text, enabled, controller)
            }
        }
        if (foods.isNotEmpty()) {
            if (meals.isNotEmpty()) groupDivider()
            resultCaption(R.string.meal_search_foods_caption)
            foods.forEachIndexed { index, component ->
                if (index > 0) groupDivider()
                componentSuggestionRow(component, match, enabled) { controller.onSearchComponentPicked(component) }
            }
        }
        if (text.isNotEmpty()) {
            if (meals.isNotEmpty() || foods.isNotEmpty()) groupDivider()
            newFoodRows(text, hasComponents, enabled, controller)
        }
    }
}

/** "New food" and, while the form has no components, "Save without parsing" (D182). */
@Composable
private fun newFoodRows(text: String, hasComponents: Boolean, enabled: Boolean, controller: MealFormController) {
    suggestionRow(
        content = SuggestionRowContent(title = stringResource(R.string.meal_food_new, text), subtitle = null),
        enabled = enabled,
        onClick = controller::onSearchNewPicked,
    )
    if (!hasComponents) {
        groupDivider()
        suggestionRow(
            content = SuggestionRowContent(
                title = stringResource(R.string.meal_save_unparsed),
                subtitle = stringResource(R.string.meal_save_unparsed_hint),
            ),
            enabled = enabled,
            onClick = controller::onSaveWithoutParsing,
        )
    }
}

@Composable
private fun resultCaption(captionRes: Int) {
    mealSectionLabel(
        text = stringResource(captionRes).uppercase(Locale.getDefault()),
        modifier = Modifier.padding(horizontal = DdiaryDimensions.space3, vertical = DdiaryDimensions.space1),
        isHeading = true,
    )
}

@Composable
private fun mealResultRow(
    record: MealRecord,
    query: String,
    enabled: Boolean,
    controller: MealFormController,
) {
    val formatter = rememberMealFormatter()
    // A meal without carbs is shown as unknown, never as "0 g" (D186).
    val carbs = record.carbsGrams
    suggestionRow(
        content = SuggestionRowContent(
            title = record.suggestionTitle(),
            subtitle = if (carbs == null) {
                stringResource(R.string.meal_suggestion_meal_no_carbs)
            } else {
                stringResource(R.string.meal_suggestion_meal, formatter.formatWhole(carbs))
            },
            highlight = query,
            trailing = carbs?.let { stringResource(R.string.meal_component_carbs, formatter.formatWhole(it)) },
        ),
        enabled = enabled,
        onClick = { controller.onSearchMealPicked(record) },
    )
}
