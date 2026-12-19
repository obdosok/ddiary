package com.ddiary.ui.full.calibration

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.settings.settingsGroup
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Settings → Sensor: the "Meter calibration" switch and its turn-off dialog (UI spec 0011 sections 2 and 4). */
@Composable
fun calibrationSettingSection(state: CalibrationUiState, actions: CalibrationActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    settingsGroup(heading = stringResource(R.string.calibration_section)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .toggleable(value = state.model.enabled, role = Role.Switch, onValueChange = actions.onSettingChanged)
                .padding(vertical = DdiaryDimensions.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.calibration_setting),
                style = typography.body,
                color = colors.glucoseValue,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = state.model.enabled, onCheckedChange = null)
        }
    }
    if (state.offDialog) offDialog(actions)
}

@Composable
private fun offDialog(actions: CalibrationActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    AlertDialog(
        onDismissRequest = actions.onOffDismiss,
        title = { Text(text = stringResource(R.string.calibration_setting), style = typography.title) },
        text = { Text(text = stringResource(R.string.calibration_off_dialog_text)) },
        confirmButton = {
            TextButton(onClick = actions.onOffConfirm, modifier = buttonModifier) {
                Text(text = stringResource(R.string.calibration_off_confirm), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onOffDismiss, modifier = buttonModifier) {
                Text(text = stringResource(CoreR.string.common_cancel), style = typography.label)
            }
        },
    )
}
