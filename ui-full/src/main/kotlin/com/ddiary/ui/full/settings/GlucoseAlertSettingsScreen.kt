package com.ddiary.ui.full.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AlertSettings
import com.ddiary.insights.TargetRange
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.settings.settingsGroup
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The glucose alert settings screen of the `full` edition (UI spec 0017). */
@Composable
fun glucoseAlertSettingsScreen(
    state: GlucoseAlertSettingsUiState,
    status: AlertSystemStatus,
    actions: GlucoseAlertSettingsActions,
    displayUnit: DisplayUnit,
    contentPadding: PaddingValues,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(modifier = Modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            TextButton(onClick = actions.onBack, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
                Text(text = stringResource(CoreR.string.settings_title))
            }
            Text(
                text = stringResource(R.string.alert_settings_title),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            statusBanners(status, actions)
            lowGroup(state.settings, state.range, displayUnit, actions)
            highGroup(state.settings, state.range, displayUnit, actions)
            noDataGroup(state.settings, actions)
            soundGroup(state.settings, status, actions)
            if (state.saveFailed) {
                Text(
                    text = stringResource(CoreR.string.settings_save_error),
                    style = typography.body,
                    color = colors.validationError,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
    state.picker?.let { picker -> alertPickerDialog(picker, picker.current(state.settings), actions) }
}

@Composable
private fun statusBanners(status: AlertSystemStatus, actions: GlucoseAlertSettingsActions) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        if (status.notificationsOff) {
            alertBanner(
                text = stringResource(R.string.alert_settings_notifications_off),
                actionLabel = stringResource(R.string.alert_settings_open_settings),
                onAction = actions.onOpenNotificationSettings,
            )
        }
        if (status.backgroundUpdatesOff) {
            alertBanner(
                text = stringResource(R.string.alert_settings_background_off),
                actionLabel = stringResource(R.string.alert_settings_turn_on),
                onAction = actions.onTurnOnBackgroundUpdates,
            )
        }
    }
}

@Composable
private fun lowGroup(
    settings: AlertSettings,
    range: TargetRange,
    unit: DisplayUnit,
    actions: GlucoseAlertSettingsActions,
) {
    val formatter = rememberGlucoseFormatter()
    val bound = "${formatter.formatValue(range.low, unit)} ${formatter.formatUnit(unit)}"
    settingsGroup(heading = stringResource(R.string.alert_settings_section_low)) {
        alertSwitchRow(
            label = stringResource(R.string.alert_settings_low),
            supporting = stringResource(R.string.alert_settings_low_bound, bound),
            checked = settings.lowEnabled,
            onChange = actions.onLowEnabledChanged,
        )
        if (settings.lowEnabled) {
            pickerRow(AlertPicker.LOW_REALERT, settings, actions)
            alertSwitchRow(
                label = stringResource(R.string.alert_settings_rescue_pause),
                supporting = null,
                checked = settings.rescuePauseMinutes != null,
                onChange = actions.onRescuePauseEnabledChanged,
            )
            if (settings.rescuePauseMinutes != null) pickerRow(AlertPicker.RESCUE_PAUSE, settings, actions)
            pickerRow(AlertPicker.PERSISTENT_LOW, settings, actions)
        }
    }
}

@Composable
private fun highGroup(
    settings: AlertSettings,
    range: TargetRange,
    unit: DisplayUnit,
    actions: GlucoseAlertSettingsActions,
) {
    val formatter = rememberGlucoseFormatter()
    val bound = "${formatter.formatValue(range.high, unit)} ${formatter.formatUnit(unit)}"
    settingsGroup(heading = stringResource(R.string.alert_settings_section_high)) {
        alertSwitchRow(
            label = stringResource(R.string.alert_settings_high),
            supporting = stringResource(R.string.alert_settings_high_bound, bound),
            checked = settings.highEnabled,
            onChange = actions.onHighEnabledChanged,
        )
        if (settings.highEnabled) {
            pickerRow(AlertPicker.HIGH_DELAY, settings, actions)
            pickerRow(AlertPicker.HIGH_REALERT, settings, actions)
        }
    }
}

@Composable
private fun noDataGroup(settings: AlertSettings, actions: GlucoseAlertSettingsActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    settingsGroup(heading = stringResource(R.string.alert_settings_section_no_data)) {
        pickerRow(AlertPicker.NO_DATA, settings, actions)
        Text(
            text = stringResource(R.string.alert_settings_no_data_note),
            style = typography.body,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun soundGroup(settings: AlertSettings, status: AlertSystemStatus, actions: GlucoseAlertSettingsActions) {
    settingsGroup(heading = stringResource(R.string.alert_settings_section_sound)) {
        pickerRow(AlertPicker.SOUND, settings, actions)
        alertDndRow(allowed = status.dndAllowed, onOpenSettings = actions.onOpenDndSettings)
    }
}

@Composable
private fun pickerRow(picker: AlertPicker, settings: AlertSettings, actions: GlucoseAlertSettingsActions) {
    alertPickerRow(picker, picker.current(settings)) { actions.onPickerOpen(picker) }
}
