package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Meal form layout: favourites, description with suggestions, components, "+ Component" search, details. */
@Composable
internal fun mealForm(state: MealFormUiState, controller: MealFormController, editing: Boolean, deleting: Boolean) {
    val enabled = !state.isSaving
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4)) {
        if (state.isEmptyNewForm(editing)) {
            mealQuickChips(state.favourites, enabled, controller)
            mealRecentChips(state.recent, enabled, controller)
        }
        if (editing && state.mealFavouriteName() != null) {
            mealFavouriteChip(state.hasMealFavourite(), enabled && !deleting, controller::onMealFavouriteToggled)
        }
        mealDescriptionField(state, controller, enabled)
        componentsSection(state, controller, enabled)
        addComponentSection(state, controller, enabled)
        mealDetailsSection(state, controller, enabled)
    }
}

@Composable
private fun mealFavouriteChip(inFavourites: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        label = {
            Text(
                text = stringResource(
                    if (inFavourites) R.string.meal_favourite_meal_remove else R.string.meal_favourite_meal_add,
                ),
                style = typography.label,
            )
        },
    )
}

@Composable
private fun componentsSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(
            text = stringResource(R.string.meal_components_label),
            style = typography.label,
            modifier = Modifier.semantics { heading() },
        )
        state.components.forEach { draft ->
            val key = draft.key
            if (state.expandedKey == key) {
                mealComponentEditor(
                    draft = draft,
                    errors = state.errors[key],
                    enabled = enabled,
                    controller = controller,
                    summary = MealEditorSummary(
                        carbsGrams = state.componentCarbs(key),
                        inFavourites = state.hasComponentFavourite(draft.nameText),
                    ),
                )
            } else {
                mealComponentRow(
                    draft = draft,
                    carbsGrams = state.componentCarbs(key),
                    enabled = enabled,
                    onExpand = { controller.onComponentExpanded(key) },
                )
            }
        }
    }
}
