package com.ddiary.ui.screen.pen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.diary.PenImportWindow
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** New pen state: the insulin in this pen and the first-import window (UI spec 0009 section 2). */
@Composable
internal fun newPenContent(state: PenSheetUiState.NewPen, controller: PenSheetController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    penSheetFrame(
        footer = {
            secondaryAction(
                text = stringResource(R.string.common_cancel),
                onClick = controller::onDismiss,
                enabled = !state.isSaving,
            )
            primaryAction(
                text = stringResource(R.string.common_save),
                onClick = controller::onSave,
                enabled = state.canSave,
            )
        },
    ) {
        Text(
            text = stringResource(R.string.nfc_pen_new_title),
            style = typography.title,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.nfc_pen_new_subtitle, state.model, state.serialTail, state.doseCount),
            style = typography.body,
        )
        Text(text = stringResource(R.string.nfc_pen_which_insulin), style = typography.label)
        insulinChips(R.string.insulin_type_bolus, state.bolusInsulins, state, controller)
        insulinChips(R.string.insulin_type_basal, state.basalInsulins, state, controller)
        Text(text = stringResource(R.string.nfc_pen_import_window), style = typography.label)
        windowChips(state, controller)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun insulinChips(
    groupLabel: Int,
    insulins: List<InsulinCatalogEntry>,
    state: PenSheetUiState.NewPen,
    controller: PenSheetController,
) {
    if (insulins.isEmpty()) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(text = stringResource(groupLabel), style = typography.meta)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        insulins.forEach { entry ->
            FilterChip(
                selected = entry.id == state.selectedInsulinId,
                onClick = { controller.onInsulinSelected(entry.id) },
                enabled = !state.isSaving,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = entry.name, style = typography.label) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun windowChips(state: PenSheetUiState.NewPen, controller: PenSheetController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        listOf(
            PenImportWindow.LAST_7_DAYS to R.string.nfc_pen_window_7_days,
            PenImportWindow.ALL to R.string.nfc_pen_window_all,
        ).forEach { (window, label) ->
            FilterChip(
                selected = state.window == window,
                onClick = { controller.onWindowSelected(window) },
                enabled = !state.isSaving,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(label), style = typography.label) },
            )
        }
    }
}
