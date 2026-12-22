package com.ddiary.ui.screen.settings

import androidx.annotation.StringRes
import com.ddiary.ui.R

internal enum class SettingsStartGroup(@StringRes val headingRes: Int) {
    DIABETES(R.string.settings_group_diabetes),
    DATA(R.string.settings_group_data),
    APP(R.string.settings_group_app),
}

internal enum class SettingsStartRowId {
    INSULINS,
    RANGE_ALERTS,
    FORECAST_MODEL,
    FOOD_AI,
    DATA_SOURCES,
    BACKGROUND,
    DISPLAY,
    ABOUT,
}

/** The groups and rows of the start screen; the `full` rows exist only when `:ui-full` supplies them. */
internal fun settingsStartGroups(
    hasRangeAlerts: Boolean,
    hasForecastModel: Boolean,
): List<Pair<SettingsStartGroup, List<SettingsStartRowId>>> = listOf(
    SettingsStartGroup.DIABETES to listOfNotNull(
        SettingsStartRowId.INSULINS,
        SettingsStartRowId.RANGE_ALERTS.takeIf { hasRangeAlerts },
        SettingsStartRowId.FORECAST_MODEL.takeIf { hasForecastModel },
        SettingsStartRowId.FOOD_AI,
    ),
    SettingsStartGroup.DATA to listOf(SettingsStartRowId.DATA_SOURCES, SettingsStartRowId.BACKGROUND),
    SettingsStartGroup.APP to listOf(SettingsStartRowId.DISPLAY, SettingsStartRowId.ABOUT),
)

internal enum class SettingsWarning(@StringRes val textRes: Int) {
    ALERTS(R.string.settings_warning_alerts),
    READING(R.string.settings_warning_reading),
}

/** The one warning of the start screen: notifications are off while a glucose alert or background updates need them. */
internal fun settingsWarning(background: BackgroundUiState, alertsOn: Boolean): SettingsWarning? = when {
    background.notificationsAllowed != false -> null
    alertsOn -> SettingsWarning.ALERTS
    background.enabled -> SettingsWarning.READING
    else -> null
}

/** Summary pieces of the Background row: on or off, then what is not allowed. */
internal fun backgroundSummaryRes(state: BackgroundUiState): List<Int> = listOfNotNull(
    if (state.enabled) R.string.settings_background_on else R.string.settings_background_off,
    R.string.settings_background_no_notifications.takeIf { state.notificationsAllowed == false },
    R.string.settings_background_no_exact_timing.takeIf { state.exactTimingAllowed == false },
)

/**
 * The screen back leads to; null on the start screen, where back leaves Settings. The AI screen sits in the
 * Food and AI section when [hasFoodAiSection].
 */
fun settingsParentRoute(route: SettingsRoute, hasFoodAiSection: Boolean = false): SettingsRoute? = when (route) {
    SettingsRoute.LIST -> null
    SettingsRoute.AI -> if (hasFoodAiSection) SettingsRoute.FOOD_AI else SettingsRoute.LIST
    SettingsRoute.CATALOG, SettingsRoute.SITES, SettingsRoute.BASAL_SCHEDULE -> SettingsRoute.INSULINS
    SettingsRoute.ABOUT, SettingsRoute.ERROR_LOG -> SettingsRoute.APP
    is SettingsRoute.InsulinEdit -> SettingsRoute.CATALOG
    is SettingsRoute.SiteEdit -> SettingsRoute.SITES
    else -> SettingsRoute.LIST
}
