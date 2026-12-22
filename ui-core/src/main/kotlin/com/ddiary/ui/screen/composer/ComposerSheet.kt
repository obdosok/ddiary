package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.EventTime
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.datePickerDialog
import com.ddiary.ui.screen.manualglucose.outOfRangeDialog
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.screen.manualglucose.timePickerDialog
import com.ddiary.ui.theme.DdiaryColors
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
 * The component page replaces the whole body. Otherwise only the title row and the footer
 * are fixed (the pinned meal total card sits above the scroll); with [imeVisible] it hides (T04.30, D169).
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
            sheetHeader(
                editing = state.editingRecordId != null,
                typography = typography,
                onCancel = { viewModel.onDismissRequested() },
            )
            CompositionLocalProvider(LocalNameFieldTracker provides nameField) {
                sheetBody(state, viewModel, onShowOnChart, imeVisible, enabled = !isSaving && !state.isDeleting)
            }
        }
    }
}

@Composable
private fun ColumnScope.sheetBody(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    imeVisible: Boolean,
    enabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val importedMeal = state.importedMeal
    if (importedMeal == null) {
        if (state.showsTotalCard(imeVisible)) mealTotalsBar(state = state.meal)
        sheetScrollBody(state, viewModel, onShowOnChart, enabled)
        sheetFooter(state = state, viewModel = viewModel, typography = typography)
    } else {
        typeTabs(
            selected = state.selectedTab,
            onSelected = viewModel::onTabSelected,
            enabled = state.editingRecordId == null,
        )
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
        if (!searching) {
            typeTabs(
                selected = state.selectedTab,
                onSelected = viewModel::onTabSelected,
                enabled = state.editingRecordId == null,
            )
            timeChip(state = state.time, enabled = enabled, controller = viewModel.timeChip)
            editorChips(state, viewModel, onShowOnChart, enabled = enabled)
        }
        when (state.selectedTab) {
            ComposerTab.MEAL -> mealForm(
                state = state.meal,
                controller = viewModel.mealForm,
                editing = state.editingRecordId != null,
                deleting = state.isDeleting,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun editorChips(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    if (state.editingRecordId == null) return
    if (state.selectedTab != ComposerTab.MEAL && onShowOnChart == null) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        if (state.selectedTab == ComposerTab.MEAL) {
            repeatMealChip(enabled = enabled, onClick = viewModel.repeatMeal::onRequested, typography = typography)
        }
        if (onShowOnChart != null) {
            showOnChartChip(
                enabled = enabled,
                onClick = { viewModel.onShowOnChart()?.let(onShowOnChart) },
                typography = typography,
            )
        }
    }
}

@Composable
private fun sheetHeader(editing: Boolean, typography: DdiaryTypography, onCancel: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(if (editing) R.string.composer_title_edit else R.string.composer_title_new),
            style = typography.title,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        TextButton(
            onClick = onCancel,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.common_cancel), style = typography.label)
        }
    }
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
