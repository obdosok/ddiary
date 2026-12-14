package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.datePickerDialog
import com.ddiary.ui.screen.manualglucose.outOfRangeDialog
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.screen.manualglucose.timePickerDialog
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlinx.coroutines.launch

/**
 * Composer bottom sheet: frame, tabs, time chip, the selected form, and the 56 dp footer action
 * (docs/specs/ui/0013-home-and-app-shell.md). It is hosted by the app shell from T11.28.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun composerSheet(viewModel: ComposerViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = {
            // A dirty sheet keeps the surface in place behind the discard dialog.
            if (viewModel.onDismissRequested()) scope.launch { sheetState.show() }
        },
        sheetState = sheetState,
    ) {
        sheetContent(state = state, viewModel = viewModel)
    }
    composerDialogs(state = state, viewModel = viewModel)
}

/** Localized "Saved" snackbar text for the host shell; keeps the :ui-core R class out of the apps. */
@Composable
fun composerSavedMessage(): String = stringResource(R.string.composer_saved)

@Composable
private fun sheetContent(state: ComposerUiState, viewModel: ComposerViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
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
        sheetHeader(typography = typography, onCancel = { viewModel.onDismissRequested() })
        typeTabs(selected = state.selectedTab, onSelected = viewModel::onTabSelected)
        timeChip(
            state = state.time,
            enabled = !state.glucose.isSaving,
            onNowClicked = viewModel.timeChip::onNowClicked,
            onEarlierClicked = viewModel.timeChip::onEarlierClicked,
            onChipClicked = viewModel.timeChip::onTimeChipClicked,
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
        ) {
            when (state.selectedTab) {
                ComposerTab.GLUCOSE -> glucoseForm(
                    state = state.glucose,
                    onValueChange = viewModel.glucoseForm::onValueChanged,
                )
            }
        }
        saveErrorBanner(visible = state.glucose.saveErrorVisible)
        saveButton(
            isSaving = state.glucose.isSaving,
            onClick = viewModel.glucoseForm::onSaveClicked,
            typography = typography,
        )
    }
}

@Composable
private fun sheetHeader(typography: DdiaryTypography, onCancel: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.composer_title_new),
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
private fun saveButton(isSaving: Boolean, onClick: () -> Unit, typography: DdiaryTypography) {
    Button(
        onClick = onClick,
        enabled = !isSaving,
        modifier = Modifier
            .fillMaxWidth()
            .height(DdiaryDimensions.primaryActionHeight)
            .semantics { if (isSaving) liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = stringResource(if (isSaving) R.string.manual_glucose_saving else R.string.common_save),
            style = typography.label,
        )
    }
}

@Composable
private fun composerDialogs(state: ComposerUiState, viewModel: ComposerViewModel) {
    state.glucose.pendingOutOfRange?.let { confirmation ->
        outOfRangeDialog(
            confirmation = confirmation,
            onConfirm = viewModel.glucoseForm::onOutOfRangeConfirmed,
            onDismiss = viewModel.glucoseForm::onOutOfRangeDismissed,
        )
    }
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
        discardDialog(onKeepEditing = viewModel::onDiscardDismissed, onDiscard = viewModel::onDiscardConfirmed)
    }
}
