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
 * Meal form layout (UI spec 0003 section 2a). An empty new form: the search field, the time row, the Repeat list.
 * With a component or a photo, and in the editor: the time row, the Added group with "Add more", the suggestions
 * and the details; the total is the sheet's head. On the search screen only the field and the results are left.
 */
@Composable
internal fun ColumnScope.mealForm(
    state: MealFormUiState,
    controller: MealFormController,
    editing: Boolean,
    deleting: Boolean,
    timeRow: @Composable () -> Unit,
) {
    val enabled = !state.isSaving
    val searching = state.searchScreen()
    val filled = state.showsAddedGroup(editing)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
        val addedNames = state.components.map { it.nameText.trim() }.filter { it.isNotEmpty() }
        if (!editing) LaunchedEffect(addedNames) { controller.refreshTogether(addedNames) }
        val parsing = state.ai.inFlight && !state.ai.refining
        val launcher = if (controller.photosWired) rememberMealPhotoLauncher(controller) else null
        if (!searching && filled) {
            timeRow()
            if (editing) mealFavouriteChip(state, controller, enabled && !deleting)
        }
        aboveTheField(state, controller, launcher, filled)
        // One call site, so the node keeps its focus and cursor when the search screen starts and ends.
        if (searching || !filled || state.isTitleOnlyEditor()) {
            searchFieldRow(state, controller, launcher, enabled)
        }
        if (!searching && !filled) timeRow()
        aiErrorBanner(state.ai)
        mealLabelSheet(state, controller, launcher)
        if (!parsing) belowTheField(state, controller, editing)
    }
    mealAiDialogs(state.ai.gate, controller)
}

/** The parsing block while a new request runs, else the Added group of a filled form. */
@Composable
private fun aboveTheField(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    filled: Boolean,
) {
    if (state.ai.inFlight && !state.ai.refining) {
        aiParsingBlock(state, controller)
    } else if (!state.searchScreen() && filled) {
        addedSection(state, controller, !state.isSaving, launcher)
    }
}

/** The inline results while the search is active, else the suggestions and the details. */
@Composable
private fun ColumnScope.belowTheField(state: MealFormUiState, controller: MealFormController, editing: Boolean) {
    val enabled = !state.isSaving
    if (state.search.active) {
        searchResults(state, controller, enabled)
    } else {
        if (!editing) mealRepeatList(state, controller, enabled)
        if (editing || state.components.isNotEmpty()) mealDetailsSection(state, controller, enabled)
    }
}

/** A new meal gets its Added group with the first component or photo; the editor always has it. */
internal fun MealFormUiState.showsAddedGroup(editing: Boolean): Boolean =
    editing || components.isNotEmpty() || photos.isNotEmpty()

/** The search field with its camera and barcode buttons. */
@Composable
private fun searchFieldRow(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    enabled: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            mealSearchField(
                search = state.search,
                hasComponents = state.components.isNotEmpty(),
                controller = controller,
                enabled = enabled,
                searching = state.searchScreen(),
            )
        }
        mealCaptureButtons(state, controller, launcher, enabled)
    }
}

/** The camera and barcode buttons, next to the field and in the "Add more" row. */
@Composable
internal fun mealCaptureButtons(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    enabled: Boolean,
) {
    if (launcher != null) mealPhotoButton(launcher, enabled && state.canAddPhoto())
    if (controller.labelSheetOffered(launcher)) mealBarcodeButton(controller, enabled && state.canChangePhotos())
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

@Composable
private fun mealFavouriteChip(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    if (state.mealFavouriteName() == null) return
    val inFavourites = state.hasMealFavourite()
    AssistChip(
        onClick = controller::onMealFavouriteToggled,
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
