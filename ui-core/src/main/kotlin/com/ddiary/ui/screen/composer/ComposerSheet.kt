package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
fun composerSheet(
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = {
            // A dirty sheet keeps the surface in place behind the discard dialog.
            if (viewModel.onDismissRequested()) scope.launch { sheetState.show() }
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

/** Only the title row and the footer are fixed; with [imeVisible] the meal totals hide (T04.30, D169). */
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
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(
                start = DdiaryDimensions.screenPadding,
                end = DdiaryDimensions.screenPadding,
                bottom = DdiaryDimensions.screenPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        sheetHeader(
            editing = state.editingRecordId != null,
            typography = typography,
            onCancel = { viewModel.onDismissRequested() },
        )
        val importedMeal = state.importedMeal
        if (importedMeal == null) {
            sheetScrollBody(state, viewModel, onShowOnChart, enabled = !isSaving && !state.isDeleting)
            sheetFooter(state = state, viewModel = viewModel, typography = typography, showTotals = !imeVisible)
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
}

@Composable
private fun ColumnScope.sheetScrollBody(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        typeTabs(
            selected = state.selectedTab,
            onSelected = viewModel::onTabSelected,
            enabled = state.editingRecordId == null,
        )
        timeChip(state = state.time, enabled = enabled, controller = viewModel.timeChip)
        editorChips(state, viewModel, onShowOnChart, enabled = enabled)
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
        }
    }
}

@Composable
private fun editorChips(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
    enabled: Boolean,
) {
    if (state.editingRecordId == null) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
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

@Composable
private fun sheetFooter(
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    typography: DdiaryTypography,
    showTotals: Boolean,
) {
    val editing = state.editingRecordId != null
    if (editing) {
        saveErrorBanner(visible = state.deleteErrorVisible, messageRes = R.string.delete_error)
    }
    when (state.selectedTab) {
        ComposerTab.MEAL -> {
            if (showTotals) mealTotalsBar(state = state.meal)
            if (state.meal.noComponentsError) {
                Text(
                    text = stringResource(R.string.meal_error_no_components),
                    color = DdiaryColors.from(MaterialTheme.colorScheme).validationError,
                    style = typography.meta,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            saveErrorBanner(visible = state.meal.saveErrorVisible, messageRes = R.string.meal_save_error)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.meal.isSaving,
                    enabled = !state.isDeleting,
                    onSave = viewModel.mealForm::onSaveClicked,
                    savingLabelRes = R.string.meal_saving,
                ),
                onDelete = viewModel.recordActions::onDeleteRequested,
                typography = typography,
            )
        }

        ComposerTab.INSULIN -> {
            saveErrorBanner(visible = state.insulin.saveErrorVisible, messageRes = R.string.insulin_save_error)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.insulin.isSaving,
                    enabled = !state.isDeleting,
                    onSave = viewModel.insulinForm::onSaveClicked,
                    savingLabelRes = R.string.insulin_saving,
                ),
                onDelete = viewModel.recordActions::onDeleteRequested,
                typography = typography,
            )
        }

        ComposerTab.GLUCOSE -> {
            saveErrorBanner(visible = state.glucose.saveErrorVisible)
            footerActions(
                editing = editing,
                save = FooterSave(
                    isSaving = state.glucose.isSaving,
                    enabled = !state.isDeleting,
                    onSave = viewModel.glucoseForm::onSaveClicked,
                    savingLabelRes = R.string.manual_glucose_saving,
                ),
                onDelete = viewModel.recordActions::onDeleteRequested,
                typography = typography,
            )
        }
    }
}

private data class FooterSave(
    val isSaving: Boolean,
    val enabled: Boolean,
    val onSave: () -> Unit,
    val savingLabelRes: Int,
)

@Composable
private fun footerActions(
    editing: Boolean,
    save: FooterSave,
    onDelete: () -> Unit,
    typography: DdiaryTypography,
) {
    if (!editing) {
        saveButton(
            save = save,
            typography = typography,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        TextButton(
            onClick = onDelete,
            enabled = save.enabled && !save.isSaving,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.composer_delete), style = typography.label)
        }
        saveButton(
            save = save,
            typography = typography,
            modifier = Modifier.weight(1f),
        )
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
        AssistChip(
            onClick = onCancel,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            label = { Text(text = stringResource(R.string.common_cancel), style = typography.label) },
        )
    }
}

@Composable
private fun saveButton(
    save: FooterSave,
    typography: DdiaryTypography,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = save.onSave,
        enabled = save.enabled && !save.isSaving,
        modifier = modifier
            .height(DdiaryDimensions.primaryActionHeight)
            .semantics { if (save.isSaving) liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = stringResource(if (save.isSaving) save.savingLabelRes else R.string.common_save),
            style = typography.label,
        )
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
