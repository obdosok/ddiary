package com.ddiary.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.R
import com.ddiary.ui.screen.home.ageBetweenUtcMs
import com.ddiary.ui.screen.home.ageText
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Settings → Data sources → NFC pens: the NFC state rows, the pen list and its sheets (UI spec 0009 section 2). */
@Composable
fun nfcPensSection(state: NfcPensUiState, actions: NfcPensActions, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_nfc_pens),
            style = typography.body,
            color = colors.glucoseValue,
            modifier = Modifier
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .padding(top = DdiaryDimensions.space2)
                .semantics { heading() },
        )
        if (state.saveError) settingsSaveErrorBanner()
        nfcStateRow(state.nfc, actions.onOpenNfcSettings)
        if (state.pens.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_nfc_pens_empty),
                style = typography.meta,
                color = colors.glucoseUnit,
                modifier = Modifier.padding(vertical = DdiaryDimensions.space2),
            )
        }
        state.pens.forEach { pen -> nfcPenRow(pen, state.nowMs, onClick = { actions.onPenClick(pen.serial) }) }
    }
    nfcPenDialogs(state, actions)
}

@Composable
private fun nfcStateRow(nfc: NfcState, onOpenSettings: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    if (nfc == NfcState.ON) return
    val textRes = if (nfc == NfcState.OFF) R.string.settings_nfc_off else R.string.settings_nfc_missing
    Column(modifier = Modifier.padding(vertical = DdiaryDimensions.space2)) {
        Text(text = stringResource(textRes), style = typography.body, color = colors.glucoseUnit)
        if (nfc == NfcState.OFF) {
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.settings_nfc_open_settings), style = typography.label)
            }
        }
    }
}

@Composable
private fun nfcPenRow(pen: NfcPenRow, nowMs: Long, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = DdiaryDimensions.space2),
    ) {
        Text(text = pen.insulinName, style = typography.body, color = colors.glucoseValue)
        Text(
            text = stringResource(
                R.string.settings_nfc_pen_row_subtitle,
                pen.model,
                pen.lastFour,
                ageText(ageBetweenUtcMs(pen.lastReadUtcMs, nowMs)),
            ),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun nfcPenDialogs(state: NfcPensUiState, actions: NfcPensActions) {
    when (val dialog = state.dialog) {
        null -> Unit
        is NfcPenDialog.Actions -> nfcPenActionSheet(actions)
        is NfcPenDialog.ChangeInsulin -> nfcPenInsulinSheet(state, dialog, actions)
        is NfcPenDialog.ForgetConfirm -> nfcForgetDialog(actions)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun nfcPenActionSheet(actions: NfcPensActions) {
    ModalBottomSheet(
        onDismissRequest = actions.onDialogDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = DdiaryDimensions.space4)) {
            sheetActionRow(stringResource(R.string.settings_nfc_pen_change_insulin), actions.onChangeInsulinClick)
            sheetActionRow(stringResource(R.string.settings_nfc_pen_forget), actions.onForgetClick)
        }
    }
}

@Composable
private fun sheetActionRow(label: String, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = label,
        style = typography.body,
        color = colors.glucoseValue,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = DdiaryDimensions.space3),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun nfcPenInsulinSheet(state: NfcPensUiState, dialog: NfcPenDialog.ChangeInsulin, actions: NfcPensActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    ModalBottomSheet(
        onDismissRequest = actions.onDialogDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(
                text = stringResource(R.string.settings_nfc_pen_which_insulin),
                style = typography.title,
                modifier = Modifier.semantics { heading() },
            )
            InsulinCategory.entries.forEach { category ->
                val insulins = state.visibleInsulins.filter { it.category == category }
                if (insulins.isNotEmpty()) {
                    Text(text = stringResource(category.labelRes), style = typography.meta)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                    ) {
                        insulins.forEach { insulin ->
                            FilterChip(
                                selected = insulin.id == dialog.chosenInsulinId,
                                onClick = { actions.onInsulinChosen(insulin.id) },
                                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                                label = { Text(text = insulin.name, style = typography.label) },
                            )
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                TextButton(
                    onClick = actions.onDialogDismiss,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) { Text(text = stringResource(R.string.common_cancel), style = typography.label) }
                Button(
                    onClick = actions.onInsulinSave,
                    enabled = dialog.chosenInsulinId.isNotEmpty(),
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) { Text(text = stringResource(R.string.common_save), style = typography.label) }
            }
        }
    }
}

@Composable
private fun nfcForgetDialog(actions: NfcPensActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    AlertDialog(
        onDismissRequest = actions.onDialogDismiss,
        text = { Text(text = stringResource(R.string.settings_nfc_pen_forget_confirm), style = typography.body) },
        confirmButton = {
            TextButton(
                onClick = actions.onForgetConfirm,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) { Text(text = stringResource(R.string.settings_nfc_pen_forget), style = typography.label) }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onDialogDismiss,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) { Text(text = stringResource(R.string.common_cancel), style = typography.label) }
        },
    )
}

private val InsulinCategory.labelRes: Int
    get() = when (this) {
        InsulinCategory.BOLUS -> R.string.insulin_type_bolus
        InsulinCategory.BASAL -> R.string.insulin_type_basal
    }
