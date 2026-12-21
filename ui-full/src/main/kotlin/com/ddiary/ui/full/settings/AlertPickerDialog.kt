package com.ddiary.ui.full.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Single-choice dialog: choosing an option saves at once, Cancel closes (UI spec 0017 section 4). */
@Composable
internal fun alertPickerDialog(picker: AlertPicker, current: Int?, actions: GlucoseAlertSettingsActions) {
    Dialog(onDismissRequest = actions.onPickerCancel) {
        alertPickerDialogContent(picker, current, actions, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun alertPickerDialogContent(
    picker: AlertPicker,
    current: Int?,
    actions: GlucoseAlertSettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.space6),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(text = stringResource(picker.dialogTitle()), style = typography.title, color = colors.glucoseValue)
            Column(modifier = Modifier.selectableGroup()) {
                picker.options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DdiaryDimensions.minTouchTarget)
                            .selectable(
                                selected = option == current,
                                role = Role.RadioButton,
                                onClick = { actions.onPickerChosen(option) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
                    ) {
                        RadioButton(selected = option == current, onClick = null)
                        Text(text = picker.optionText(option), style = typography.body, color = colors.glucoseValue)
                    }
                }
            }
            TextButton(
                onClick = actions.onPickerCancel,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(CoreR.string.common_cancel))
            }
        }
    }
}
