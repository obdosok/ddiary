package com.ddiary.ui.screen.composer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Meal form layout: the Added block with components, the search field, then either the inline results (field
 * focused or with text) or the Repeat list and details (UI spec 0003 section 2a). Details appear with the first
 * component; an existing meal always shows them.
 */
@Composable
internal fun mealForm(state: MealFormUiState, controller: MealFormController, editing: Boolean, deleting: Boolean) {
    val enabled = !state.isSaving
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        if (editing && state.mealFavouriteName() != null) {
            mealFavouriteChip(state.hasMealFavourite(), enabled && !deleting, controller::onMealFavouriteToggled)
        }
        val hasComponents = state.components.isNotEmpty()
        val addedNames = state.components.map { it.nameText.trim() }.filter { it.isNotEmpty() }
        if (!editing) LaunchedEffect(addedNames) { controller.refreshTogether(addedNames) }
        val parsing = state.ai.inFlight && !state.ai.refining
        val launcher = if (controller.photosWired) rememberMealPhotoLauncher(controller) else null
        mealFormHead(state, controller, launcher, parsing)
        aiErrorBanner(state.ai)
        mealLabelSheet(state, controller, launcher)
        if (parsing) {
            Unit
        } else if (state.search.active) {
            searchResults(state.search, hasComponents, controller, enabled, state.photos.size)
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
    parsing: Boolean,
) {
    val enabled = !state.isSaving
    val hasComponents = state.components.isNotEmpty()
    if (parsing) {
        aiParsingBlock(state, controller)
    } else if (hasComponents && !state.search.active) {
        addedSection(state, controller, enabled, launcher)
    } else if (state.photos.isNotEmpty()) {
        photoGroup(state, controller, launcher, enabled)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) { mealSearchField(state.search, hasComponents, controller, enabled) }
        if (launcher != null) mealPhotoButton(launcher, enabled && state.canAddPhoto())
        if (controller.labelSheetOffered(launcher)) mealBarcodeButton(controller, enabled && state.canChangePhotos())
    }
}

/** The results scroll into view as they arrive, so a small window shows them above the keyboard. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun searchResults(
    search: MealSearchState,
    hasComponents: Boolean,
    controller: MealFormController,
    enabled: Boolean,
    photoCount: Int,
) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(search.resultsQuery, search.meals, search.components) { requester.bringIntoView() }
    Column(modifier = Modifier.bringIntoViewRequester(requester)) {
        mealSearchResults(search, hasComponents, controller, enabled, photoCount)
    }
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
        if (state.photos.isNotEmpty()) mealPhotoRows(state, controller, launcher)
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
