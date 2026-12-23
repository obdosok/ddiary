package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.EventTime
import com.ddiary.ui.screen.manualglucose.datePickerDialog
import com.ddiary.ui.screen.manualglucose.outOfRangeDialog
import com.ddiary.ui.screen.manualglucose.timePickerDialog
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlinx.coroutines.launch

/**
 * Composer bottom sheet: frame, a scrolling body (tabs, time chip, the selected form), and the 56 dp footer action
 * (docs/specs/ui/0013-home-and-app-shell.md). It is hosted by the app shell from T11.28.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun composerSheetFrame(viewModel: ComposerViewModel, onShowOnChart: ((EventTime) -> Unit)?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = {
            // Back or a swipe on the component page returns to the meal; a dirty sheet stays behind the discard dialog.
            if (viewModel.closeComponentPage() || viewModel.onDismissRequested()) scope.launch { sheetState.show() }
        },
        sheetState = sheetState,
        // No IME here: the content applies it once with imePadding(), so the gap equals the keyboard height.
        contentWindowInsets = { WindowInsets.systemBars.only(WindowInsetsSides.Vertical) },
    ) {
        sheetContent(
            state = state,
            viewModel = viewModel,
            onShowOnChart = onShowOnChart,
            imeVisible = WindowInsets.isImeVisible,
        )
    }
    composerDialogs(state = state, viewModel = viewModel, onShowOnChart = onShowOnChart)
}

private fun ComposerUiState.componentPage(): MealComponentDraft? =
    if (selectedTab == ComposerTab.MEAL && importedMeal == null) meal.openComponent() else null

private fun ComposerViewModel.closeComponentPage(): Boolean {
    val current = state.value
    when {
        current.componentPage() != null -> mealForm.onComponentCollapsed()
        current.searchActive() -> mealForm.onSearchClosed()
        else -> return false
    }
    return true
}

/**
 * The component page replaces the whole body. Otherwise only the head row and the footer are fixed; with
 * [imeVisible] the meal total in the head hides (T04.30, D169). The search screen has no head.
 */
@Composable
internal fun sheetContent(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    imeVisible: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val isSaving = when (state.selectedTab) {
        ComposerTab.MEAL -> state.meal.isSaving
        ComposerTab.INSULIN -> state.insulin.isSaving
        ComposerTab.GLUCOSE -> state.glucose.isSaving
        ComposerTab.ACTIVITY -> state.activity.isSaving
    }
    val nameField = remember { NameFieldTracker() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .closesNameFieldOnOutsideTap(nameField)
            .imePadding()
            .padding(
                start = DdiaryDimensions.screenPadding,
                end = DdiaryDimensions.screenPadding,
                bottom = DdiaryDimensions.screenPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        val componentPage = state.componentPage()
        if (componentPage != null) {
            componentSheetPage(
                state = state.meal,
                draft = componentPage,
                controller = viewModel.mealForm,
                enabled = !isSaving && !state.isDeleting,
            )
        } else {
            if (!state.searchScreen()) composerHead(state, viewModel, imeVisible)
            CompositionLocalProvider(LocalNameFieldTracker provides nameField) {
                sheetBody(state, viewModel, onShowOnChart, enabled = !isSaving && !state.isDeleting)
            }
        }
    }
}

@Composable
private fun ColumnScope.sheetBody(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val importedMeal = state.importedMeal
    if (importedMeal == null) {
        sheetScrollBody(state, viewModel, onShowOnChart, enabled)
        sheetFooter(state = state, viewModel = viewModel, typography = typography)
    } else {
        importedMealBody(
            meal = importedMeal,
            state = state,
            viewModel = viewModel,
            onShowOnChart = onShowOnChart,
        )
    }
}

@Composable
private fun ColumnScope.sheetScrollBody(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    // The search screen takes the whole height so the field stays put while results come and go; only the
    // results scroll there. The nodes above the field leave the tree, the field's own node does not move.
    val searching = state.searchScreen()
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .weight(1f, fill = searching)
            .then(if (searching) Modifier else Modifier.verticalScroll(scroll)),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        val timeRow: @Composable () -> Unit = {
            timeChip(state = state.time, enabled = enabled, controller = viewModel.timeChip)
        }
        val actions: @Composable () -> Unit = { editorActions(state, viewModel, onShowOnChart, enabled) }
        if (state.selectedTab != ComposerTab.MEAL) timeRow()
        when (state.selectedTab) {
            ComposerTab.MEAL -> mealForm(
                state = state.meal,
                controller = viewModel.mealForm,
                editing = state.editingRecordId != null,
                timeRow = timeRow,
                actions = actions,
            )

            ComposerTab.INSULIN -> insulinForm(
                state = state.insulin,
                controller = viewModel.insulinForm,
                isEditing = state.editingRecordId != null,
            )

            ComposerTab.GLUCOSE -> glucoseForm(
                state = state.glucose,
                onValueChange = viewModel.glucoseForm::onValueChanged,
            )

            ComposerTab.ACTIVITY -> activityForm(
                state = state,
                validation = viewModel.activityForm.validationOf(state),
                controller = viewModel.activityForm,
            )
        }
        if (state.selectedTab != ComposerTab.MEAL) actions()
    }
}

/** "Repeat", "On chart" and "Favourite" of a meal; the other editors only have "On chart". */
@Composable
private fun editorActions(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    if (state.editingRecordId == null) return
    val meal = state.selectedTab == ComposerTab.MEAL
    val chart = onShowOnChart?.let { show -> onChartAction { viewModel.onShowOnChart()?.let(show) } }
    editorActionRow(
        actions = listOfNotNull(
            if (meal) repeatAction(viewModel.repeatMeal::onRequested) else null,
            chart,
            if (meal) mealFavouriteAction(state.meal, viewModel.mealForm) else null,
        ),
        enabled = enabled,
    )
}

private fun mealFavouriteAction(state: MealFormUiState, controller: MealFormController): EditorAction? {
    if (state.mealFavouriteName() == null) return null
    val inFavourites = state.hasMealFavourite()
    return EditorAction(
        labelRes = if (inFavourites) R.string.editor_action_in_favourites else R.string.editor_action_favourite,
        iconRes = if (inFavourites) R.drawable.ic_action_star_filled else R.drawable.ic_action_star,
        onClick = controller::onMealFavouriteToggled,
    )
}

@Composable
private fun composerDialogs(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
) {
    state.glucose.pendingOutOfRange?.let { confirmation ->
        outOfRangeDialog(
            confirmation = confirmation,
            onConfirm = viewModel.glucoseForm::onOutOfRangeConfirmed,
            onDismiss = viewModel.glucoseForm::onOutOfRangeDismissed,
        )
    }
    if (state.insulin.pickerVisible) {
        insulinPicker(
            insulins = state.insulin.insulinsOfCategory,
            selectedId = state.insulin.insulinId,
            onSelected = viewModel.insulinForm::onInsulinSelected,
            onDismiss = { viewModel.insulinForm.onPickerVisibilityChanged(false) },
        )
    }
    state.insulin.pendingDuplicate?.let { prompt ->
        duplicateInsulinDialog(
            prompt = prompt,
            onDontSave = { viewModel.insulinForm.onDuplicateAnswered(false) },
            onSave = { viewModel.insulinForm.onDuplicateAnswered(true) },
        )
    }
    mealUnitDialogForState(state, viewModel)
    val selectedLocal = state.time.selected.localDateTime()
    if (state.time.datePickerVisible) {
        datePickerDialog(
            initialDate = state.time.pendingDate ?: selectedLocal.toLocalDate(),
            onDateSelected = viewModel.timeChip::onDateSelected,
            onDismiss = { viewModel.timeChip.onDatePickerVisibilityChanged(false) },
        )
    }
    if (state.time.timePickerVisible) {
        timePickerDialog(
            initialTime = selectedLocal.toLocalTime(),
            onTimeSelected = viewModel.timeChip::onTimeSelected,
            onDismiss = { viewModel.timeChip.onTimePickerVisibilityChanged(false) },
        )
    }
    if (state.discardDialogVisible) {
        discardDialog(
            onKeepEditing = viewModel::onDiscardDismissed,
            onDiscard = {
                viewModel.onDiscardConfirmed()?.let { time -> onShowOnChart?.invoke(time) }
            },
        )
    }
    state.deletePrompt?.let { prompt ->
        deleteRecordDialog(
            prompt = prompt,
            onCancel = viewModel.recordActions::onDeleteDismissed,
            onConfirm = viewModel.recordActions::onDeleteConfirmed,
        )
    }
}

@Composable
private fun mealUnitDialogForState(state: ComposerUiState, viewModel: ComposerViewModel) {
    val unitDraft = state.meal.unitDialogFor?.let { key ->
        state.meal.components.firstOrNull { it.key == key }
    }
    if (unitDraft != null) {
        mealUnitDialog(
            current = unitDraft.unit,
            onSelected = { code -> viewModel.mealForm.onUnitSelected(unitDraft.key, code) },
            onDismiss = viewModel.mealForm::onUnitDialogDismissed,
        )
    }
}
