package com.ddiary.app.full

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.full.R as FullR
import com.ddiary.ui.full.calibration.calibrationActions
import com.ddiary.ui.full.calibration.calibrationSettingSection
import com.ddiary.ui.full.cgm.directCgmSourceRow
import com.ddiary.ui.full.model.modelParametersSummary
import com.ddiary.ui.full.settings.rangeAlertsSummary
import com.ddiary.ui.screen.settings.SettingsAppInfo
import com.ddiary.ui.screen.settings.SettingsLinkEntry
import com.ddiary.ui.screen.settings.SettingsRangeAlerts
import com.ddiary.ui.screen.settings.SettingsUiState

/** Adds the `full` rows of the Settings start screen and its sections to the shared [SettingsAppInfo]. */
@Composable
internal fun SettingsAppInfo.withFullEntries(
    settings: SettingsViewModels,
    cgm: CgmDirectShell,
    state: SettingsUiState,
): SettingsAppInfo {
    val range by settings.targetRange.state.collectAsStateWithLifecycle()
    val alerts by settings.alerts.viewModel.state.collectAsStateWithLifecycle()
    val calibration by cgm.calibration.state.collectAsStateWithLifecycle()
    val modelShell = rememberModelParametersShell()
    val model by modelShell.viewModel.state.collectAsStateWithLifecycle()
    val cgmModel = cgm.rowModel()
    val dextrose = (LocalContext.current.applicationContext as DdiaryApplication).dextrose
    val low = alerts.settings.lowEnabled
    val high = alerts.settings.highEnabled
    val sensorName = stringResource(FullR.string.cgm_direct_row_title)
    return copy(
        rangeAlerts = SettingsRangeAlerts(
            summary = rangeAlertsSummary(range.range, state.displayUnit, low, high),
            alertsOn = low || high,
            content = {
                targetRangeSettingsSection(settings.targetRange, state.displayUnit) { alertsRow(settings.alerts) }
            },
        ),
        forecastModel = SettingsLinkEntry(modelParametersSummary(model.model), modelShell::open),
        dataSourceRows = { directCgmSourceRow(cgmModel, onClick = cgm::open) },
        calibrationRows = { calibrationSettingSection(calibration, calibrationActions(cgm.calibration) {}) },
        foodAiRows = { dextroseSettingsContent(dextrose) },
        extraSourceNames = if (cgmModel.sensor != null) listOf(sensorName) else emptyList(),
    )
}
