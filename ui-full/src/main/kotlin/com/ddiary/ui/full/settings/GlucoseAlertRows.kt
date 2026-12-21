package com.ddiary.ui.full.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MINUTES_PER_HOUR = 60

@StringRes
internal fun AlertPicker.rowLabel(): Int = when (this) {
    AlertPicker.RESCUE_PAUSE -> R.string.alert_settings_rescue_pause_time
    else -> dialogTitle()
}

@StringRes
internal fun AlertPicker.dialogTitle(): Int = when (this) {
    AlertPicker.LOW_REALERT -> R.string.alert_settings_low_realert
    AlertPicker.RESCUE_PAUSE -> R.string.alert_settings_rescue_pause
    AlertPicker.PERSISTENT_LOW -> R.string.alert_settings_persistent_low
    AlertPicker.HIGH_DELAY -> R.string.alert_settings_high_delay
    AlertPicker.HIGH_REALERT -> R.string.alert_settings_high_realert
    AlertPicker.NO_DATA -> R.string.alert_settings_no_data
    AlertPicker.SOUND -> R.string.alert_settings_sound
}

/** The text of one option of [this] picker: "Off", "At once", minutes, hours, or the sound choice. */
@Composable
internal fun AlertPicker.optionText(value: Int?): String = when {
    this == AlertPicker.SOUND ->
        stringResource(if (value == 1) R.string.alert_settings_vibration_only else R.string.alert_settings_sound_on)
    value == null -> stringResource(R.string.alert_settings_off)
    this == AlertPicker.HIGH_DELAY && value == 0 -> stringResource(R.string.alert_settings_at_once)
    this == AlertPicker.HIGH_REALERT -> stringResource(R.string.alert_settings_hours, value / MINUTES_PER_HOUR)
    else -> stringResource(R.string.alert_settings_minutes, value)
}

@Composable
internal fun alertSwitchRow(label: String, supporting: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = typography.body, color = colors.glucoseValue)
            if (supporting != null) Text(text = supporting, style = typography.body, color = colors.glucoseUnit)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun alertPickerRow(picker: AlertPicker, value: Int?, onClick: () -> Unit) {
    val label = stringResource(picker.rowLabel())
    val valueText = picker.optionText(value)
    val description = stringResource(R.string.alert_settings_row_description, label, valueText)
    alertLabelValueRow(
        label = label,
        value = valueText,
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    )
}

/** A label at the start and its value at the end; large font scales wrap the value under the label. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun alertLabelValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val cell = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Box(modifier = cell, contentAlignment = Alignment.CenterStart) {
            Text(text = label, style = typography.body, color = colors.glucoseValue)
        }
        Box(modifier = cell, contentAlignment = Alignment.CenterEnd) {
            Text(text = value, style = typography.body, color = colors.glucoseUnit)
        }
    }
}

/** A banner announced politely when it appears (UI spec 0017 section 7). */
@Composable
internal fun alertBanner(text: String, actionLabel: String, onAction: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Text(
            text = text,
            style = typography.body,
            color = colors.warning,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = onAction, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
            Text(text = actionLabel)
        }
    }
}

/** The Do Not Disturb status is text, never colour alone (UI spec 0017 section 7). */
@Composable
internal fun alertDndRow(allowed: Boolean, onOpenSettings: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = DdiaryDimensions.space1)) {
            Text(
                text = stringResource(R.string.alert_settings_dnd),
                style = typography.body,
                color = colors.glucoseValue,
            )
            Text(
                text = stringResource(
                    if (allowed) R.string.alert_settings_dnd_allowed else R.string.alert_settings_dnd_not_allowed,
                ),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
        TextButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
            Text(text = stringResource(R.string.alert_settings_open_settings))
        }
    }
}
