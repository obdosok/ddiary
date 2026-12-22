package com.ddiary.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.BasalSchedule
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.InsulinDoseFormatter
import java.time.LocalTime

private const val MINUTES_PER_HOUR = 60

/** The one-line summary of a start row: what is set now (UI spec 0005, "Settings start screen"). */
@Composable
internal fun startRowSummary(
    id: SettingsStartRowId,
    state: SettingsUiState,
    appInfo: SettingsAppInfo,
): String =
    when (id) {
        SettingsStartRowId.INSULINS -> insulinsSummary(state.visibleInsulinNames, state.basalSchedule)
        SettingsStartRowId.RANGE_ALERTS -> appInfo.rangeAlerts?.summary.orEmpty()
        SettingsStartRowId.FORECAST_MODEL -> appInfo.forecastModel?.summary.orEmpty()
        SettingsStartRowId.FOOD_AI -> aiSummaryText(state.ai)
        SettingsStartRowId.DATA_SOURCES -> dataSourcesSummary(state, appInfo)
        SettingsStartRowId.BACKGROUND -> joined(backgroundSummaryRes(state.background).map { stringResource(it) })
        SettingsStartRowId.DISPLAY -> displaySummary(state.displayUnit, appInfo.language)
        SettingsStartRowId.ABOUT -> appInfo.about.versionText
    }

@Composable
private fun joined(parts: List<String>): String =
    parts.joinToString(stringResource(R.string.settings_summary_separator))

@Composable
private fun insulinsSummary(names: List<String>, basal: BasalSchedule?): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { InsulinDoseFormatter(locale) }
    val namesText = when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> stringResource(R.string.settings_catalog_summary_two, names[0], names[1])
    }
    val separator = stringResource(R.string.settings_sites_summary_separator)
    val times = basal?.doses?.joinToString(separator) { formatter.formatTimeOfDay(it.localMinuteOfDay.toLocalTime()) }
    val basalText = times?.let { stringResource(R.string.settings_insulins_basal, it) }
    return joined(listOfNotNull(namesText.takeIf { it.isNotEmpty() }, basalText))
}

private fun Int.toLocalTime(): LocalTime = LocalTime.of(this / MINUTES_PER_HOUR, this % MINUTES_PER_HOUR)

@Composable
private fun dataSourcesSummary(state: SettingsUiState, appInfo: SettingsAppInfo): String {
    val companion = stringResource(R.string.sources_companion).takeIf {
        state.dataSources.status != LocalCompanionStatus.NeverSynced
    }
    val healthConnect = stringResource(R.string.source_health_connect_title).takeIf {
        state.healthConnect.row is HealthConnectRowState.Connected
    }
    val names = listOfNotNull(companion, healthConnect) + appInfo.extraSourceNames
    return if (names.isEmpty()) stringResource(R.string.settings_data_summary_none) else joined(names)
}

@Composable
private fun displaySummary(unit: DisplayUnit, language: SettingsLanguage?): String {
    val unitText = stringResource(
        if (unit == DisplayUnit.MG_DL) R.string.manual_glucose_unit_mg_dl else R.string.manual_glucose_unit_mmol_l,
    )
    return joined(listOf(unitText, language?.displayName ?: stringResource(R.string.settings_language_system)))
}
