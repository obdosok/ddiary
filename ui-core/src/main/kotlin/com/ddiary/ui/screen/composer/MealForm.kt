package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/** Meal form layout: What you ate, favourites and recent, the Components group, details (UI spec 0003 section 2a). */
@Composable
internal fun mealForm(state: MealFormUiState, controller: MealFormController, editing: Boolean, deleting: Boolean) {
    val enabled = !state.isSaving
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        if (editing && state.mealFavouriteName() != null) {
            mealFavouriteChip(state.hasMealFavourite(), enabled && !deleting, controller::onMealFavouriteToggled)
        }
        formGroup(caption = stringResource(R.string.meal_what_you_ate_caption)) {
            mealDescriptionField(state, controller, enabled)
        }
        if (state.isEmptyNewForm(editing)) {
            mealQuickChips(state.favourites, enabled, controller)
            mealRecentChips(state.recent, enabled, controller)
        }
        componentsSection(state, controller, enabled)
        componentSearchResults(state.componentSearch, controller, enabled)
        mealDetailsSection(state, controller, enabled)
    }
}

@Composable
private fun mealFavouriteChip(inFavourites: Boolean, enabled: Boolean, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        label = {
            mealChipText(
                stringResource(
                    if (inFavourites) R.string.meal_favourite_meal_remove else R.string.meal_favourite_meal_add,
                ),
            )
        },
    )
}

@Composable
private fun componentsSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    formGroup(caption = stringResource(R.string.meal_components_label)) {
        state.components.forEach { draft ->
            val key = draft.key
            mealComponentRow(
                draft = draft,
                errors = state.errors[key],
                carbsGrams = state.componentCarbs(key),
                enabled = enabled,
                onOpen = { controller.onComponentExpanded(key) },
            )
            groupDivider()
        }
        addComponentSection(state, controller, enabled)
    }
}
