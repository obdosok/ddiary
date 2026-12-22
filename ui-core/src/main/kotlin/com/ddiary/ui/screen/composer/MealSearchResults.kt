package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

private val CAPTION_ICON_SIZE = 16.dp

/**
 * The AI card, then past meals to repeat, foods to add and "New food", each group on its own tint. The results of
 * the previous query stay, with the new text highlighted, until the new ones arrive (UI spec 0003 section 2a).
 */
@Composable
internal fun mealSearchResults(
    search: MealSearchState,
    hasComponents: Boolean,
    controller: MealFormController,
    enabled: Boolean,
    photoCount: Int = 0,
) {
    val text = search.query.trim()
    val meals = search.meals
    val foods = search.components
    if (text.isEmpty() && meals.isEmpty() && foods.isEmpty()) return
    val formatter = rememberMealFormatter()
    val match = ResultMatch(formatter, highlight = text, showSource = true)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        aiParseCard(text, photoCount, enabled, controller)
        if (meals.isNotEmpty()) {
            resultGroup(R.string.meal_search_meals_caption, R.drawable.ic_clock) {
                meals.forEachIndexed { index, record ->
                    if (index > 0) groupDivider()
                    mealResultRow(record, text, enabled, controller)
                }
            }
        }
        if (foods.isNotEmpty()) {
            resultGroup(
                captionRes = R.string.meal_search_foods_caption,
                iconRes = R.drawable.ic_meal_food,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                foods.forEachIndexed { index, component ->
                    if (index > 0) groupDivider()
                    componentSuggestionRow(component, match, enabled) {
                        controller.onSearchComponentPicked(component)
                    }
                }
            }
        }
        if (text.isNotEmpty()) {
            formGroup(caption = null) { newFoodRows(text, hasComponents, enabled, controller) }
        }
    }
}

@Composable
private fun resultGroup(
    captionRes: Int,
    iconRes: Int,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Row(
            modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            val primary = MaterialTheme.colorScheme.primary
            Icon(painterResource(iconRes), null, modifier = Modifier.size(CAPTION_ICON_SIZE), tint = primary)
            Text(
                text = stringResource(captionRes),
                style = MaterialTheme.typography.labelMedium,
                color = primary,
                modifier = Modifier.semantics { heading() },
            )
        }
        groupCard(color = color, content = content)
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
            subtitle = if (carbs == null) stringResource(R.string.meal_suggestion_meal_no_carbs) else null,
            highlight = query,
            trailing = carbs?.let { stringResource(R.string.meal_component_carbs, formatter.formatWhole(it)) },
        ),
        enabled = enabled,
        onClick = { controller.onSearchMealPicked(record) },
    )
}
