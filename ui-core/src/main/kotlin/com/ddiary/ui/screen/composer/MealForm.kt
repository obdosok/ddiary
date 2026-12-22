package com.ddiary.ui.screen.composer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Meal form layout: the Added block with the name and components, the search field, then either the inline results
 * (field focused or with text) or the Repeat list and details (UI spec 0003 section 2a). On the search screen only
 * the field and the results are left. Details appear with the first component; an existing meal always shows them.
 */
@Composable
internal fun ColumnScope.mealForm(
    state: MealFormUiState,
    controller: MealFormController,
    editing: Boolean,
    deleting: Boolean,
) {
    val enabled = !state.isSaving
    val searching = state.searchScreen()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        if (!searching && editing && state.mealFavouriteName() != null) {
            mealFavouriteChip(state.hasMealFavourite(), enabled && !deleting, controller::onMealFavouriteToggled)
        }
        val hasComponents = state.components.isNotEmpty()
        val addedNames = state.components.map { it.nameText.trim() }.filter { it.isNotEmpty() }
        if (!editing) LaunchedEffect(addedNames) { controller.refreshTogether(addedNames) }
        val parsing = state.ai.inFlight && !state.ai.refining
        val launcher = if (controller.photosWired) rememberMealPhotoLauncher(controller) else null
        mealFormHead(state, controller, launcher, editing)
        aiErrorBanner(state.ai)
        mealLabelSheet(state, controller, launcher)
        if (parsing) {
            Unit
        } else if (state.search.active) {
            searchResults(state, controller, enabled)
        } else {
            if (!editing) mealRepeatList(state, controller, enabled)
            if (editing || hasComponents) mealDetailsSection(state, controller, enabled)
        }
    }
    mealAiDialogs(state.ai.gate, controller)
}

/** The block above the field (parsing, Added or just the photos) and the field with its camera button. */
@Composable
private fun mealFormHead(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    editing: Boolean,
) {
    val enabled = !state.isSaving
    val hasComponents = state.components.isNotEmpty()
    val searching = state.searchScreen()
    if (state.ai.inFlight && !state.ai.refining) {
        aiParsingBlock(state, controller)
    } else if (!searching && (hasComponents || editing)) {
        addedSection(state, controller, enabled, launcher)
    } else if (!searching && state.photos.isNotEmpty()) {
        photoGroup(state, controller, launcher, enabled)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) { mealSearchField(state.search, hasComponents, controller, enabled) }
        if (launcher != null) mealPhotoButton(launcher, enabled && state.canAddPhoto())
        if (controller.labelSheetOffered(launcher)) mealBarcodeButton(controller, enabled && state.canChangePhotos())
    }
}

/**
 * On the search screen the results alone scroll, and return to the top only when the results of another query
 * arrive.
 */
@Composable
private fun ColumnScope.searchResults(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val scroll = rememberSaveable(state.search.resultsQuery, saver = ScrollState.Saver) { ScrollState(0) }
    val modifier = if (state.searchScreen()) Modifier.weight(1f, fill = false).verticalScroll(scroll) else Modifier
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        if (state.searchScreen() && state.photos.isNotEmpty() && state.search.query.isBlank()) {
            photoParseGroup(state, controller, enabled)
        }
        mealSearchResults(state.search, state.components.isNotEmpty(), controller, enabled, state.photos.size)
    }
}

/** On the search screen the photos are hidden; the way to parse them stays among the results. */
@Composable
private fun photoParseGroup(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    if (!controller.aiWired || state.components.isNotEmpty()) return
    formGroup(caption = null) { aiParsePhotoRow(state, enabled, controller) }
}

/** Photos with no components yet: the group holds the thumbnails and, with AI wired, the photo parse row. */
@Composable
private fun photoGroup(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    enabled: Boolean,
) {
    formGroup(caption = null) {
        mealPhotoRows(state, controller, launcher)
        aiParsePhotoRow(state, enabled, controller)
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
private fun addedSection(
    state: MealFormUiState,
    controller: MealFormController,
    enabled: Boolean,
    launcher: MealPhotoLauncher?,
) {
    val refineVersion = state.ai.current?.takeIf { state.hasAiComponent }
    val draftVersion = refineVersion?.takeUnless { it.isSavedRows }
    val caption = if (draftVersion != null) R.string.ai_added_draft else R.string.meal_added_label
    formGroup(caption = stringResource(caption)) {
        mealNameRow(state, controller, enabled)
        groupDivider()
        if (state.photos.isNotEmpty()) mealPhotoRows(state, controller, launcher)
        if (state.components.isEmpty()) aiParsePhotoRow(state, enabled, controller)
        if (draftVersion != null) aiDraftHead(state.description, draftVersion)
        state.components.forEach { draft ->
            val key = draft.key
            aiChangedRow(key in state.ai.changedKeys) {
                mealComponentRow(
                    draft = draft,
                    errors = state.errors[key],
                    totals = MealRowTotals(state.componentCarbs(key), state.componentSugars(key)),
                    enabled = enabled,
                    actions = MealRowActions(
                        onOpen = { controller.onComponentExpanded(key) },
                        onRemove = { controller.onComponentRemoved(key) },
                    ),
                )
            }
            groupDivider()
        }
        if (refineVersion != null) aiRefineLine(state.ai, controller, enabled, state.photos.isNotEmpty())
    }
}
