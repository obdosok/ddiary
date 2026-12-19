package com.ddiary.ui.screen.pen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.SourceId
import com.ddiary.ui.R
import com.ddiary.ui.screen.settings.injectionSiteLabel
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Result state; with no new doses it is the Nothing new state (UI spec 0009 section 2). */
@Composable
internal fun resultContent(state: PenSheetUiState.Result, controller: PenSheetController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val siteText = state.site?.let { injectionSiteLabel(it) } ?: stringResource(R.string.insulin_site_not_set)
    penSheetFrame(
        footer = {
            if (state.doses.isNotEmpty()) {
                secondaryAction(
                    text = stringResource(R.string.nfc_pen_undo_import),
                    onClick = controller::onUndoImport,
                    enabled = !state.isBusy,
                )
            }
            primaryAction(
                text = stringResource(R.string.nfc_pen_done),
                onClick = controller::onDismiss,
                enabled = !state.isBusy,
            )
        },
    ) {
        Text(
            text = stringResource(R.string.nfc_pen_result_title, state.insulinName),
            style = typography.title,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(
            text = stringResource(R.string.nfc_pen_result_subtitle, state.doses.size, state.alreadyInDiary, siteText),
            style = typography.body,
        )
        if (state.doses.isEmpty()) {
            Text(text = stringResource(R.string.nfc_pen_no_new), style = typography.body)
        }
        state.doses.forEach { row -> doseRow(row, enabled = !state.isBusy, onToggle = controller::onAirShotToggled) }
        state.alreadyRows.forEach { row -> alreadyRow(row) }
        if (state.actionFailed) {
            Text(
                text = stringResource(R.string.nfc_pen_error_generic),
                style = typography.meta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(text = stringResource(R.string.nfc_pen_edit_in_history), style = typography.meta)
    }
}

@Composable
private fun doseRow(row: PenDoseRow, enabled: Boolean, onToggle: (String) -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val switchLabel = stringResource(R.string.nfc_pen_air_shot_switch)
    val status = stringResource(if (row.isAirShot) R.string.nfc_pen_dose_air_shot else R.string.nfc_pen_dose_new)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            // One announcement per dose: time, units, status and the air-shot switch (UI spec 0009 section 7).
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${row.timeText} Â· ${stringResource(R.string.unit_insulin_value, row.doseText)}",
                style = typography.body,
            )
            // The air shot is told by text, not colour alone (UI spec 0009 section 7).
            Text(text = status, style = typography.meta)
        }
        Switch(
            checked = row.isAirShot,
            onCheckedChange = { onToggle(row.recordId) },
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .semantics { contentDescription = switchLabel },
        )
    }
}

@Composable
private fun alreadyRow(row: PenAlreadyRow) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${row.timeText} · ${stringResource(R.string.unit_insulin_value, row.doseText)}",
            style = typography.body,
        )
        Text(text = stringResource(R.string.nfc_pen_dose_already, sourceLabel(row.source)), style = typography.meta)
    }
}

/** The History source names where they exist, else "entered manually" or "another source" (UI spec 0009 section 6). */
@Composable
private fun sourceLabel(source: SourceId): String = when (source) {
    SourceId.NFC_PEN -> stringResource(R.string.history_source_nfc)
    SourceId.LOCAL_COMPANION -> stringResource(R.string.history_source_companion)
    SourceId.MANUAL -> stringResource(R.string.nfc_pen_source_manual)
    else -> stringResource(R.string.nfc_pen_source_other)
}
