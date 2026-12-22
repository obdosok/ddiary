package com.ddiary.ui.screen.settings

import com.ddiary.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsStartModelTest {
    @Test
    fun storeShowsThreeGroupsWithoutTheFullRows() {
        val groups = settingsStartGroups(hasRangeAlerts = false, hasForecastModel = false)
        assertEquals(
            listOf(
                SettingsStartGroup.DIABETES to listOf(SettingsStartRowId.INSULINS, SettingsStartRowId.FOOD_AI),
                SettingsStartGroup.DATA to listOf(SettingsStartRowId.DATA_SOURCES, SettingsStartRowId.BACKGROUND),
                SettingsStartGroup.APP to listOf(SettingsStartRowId.DISPLAY, SettingsStartRowId.ABOUT),
            ),
            groups,
        )
    }

    @Test
    fun fullAddsRangeAlertsAndForecastModelToDiabetesInOrder() {
        val diabetes = settingsStartGroups(hasRangeAlerts = true, hasForecastModel = true).first().second
        assertEquals(
            listOf(
                SettingsStartRowId.INSULINS,
                SettingsStartRowId.RANGE_ALERTS,
                SettingsStartRowId.FORECAST_MODEL,
                SettingsStartRowId.FOOD_AI,
            ),
            diabetes,
        )
    }

    @Test
    fun noWarningWhileNotificationsAreAllowedOrDoNotApply() {
        assertNull(settingsWarning(BackgroundUiState(enabled = true, notificationsAllowed = true), alertsOn = true))
        assertNull(settingsWarning(BackgroundUiState(enabled = true, notificationsAllowed = null), alertsOn = true))
    }

    @Test
    fun alertsOnWithoutNotificationsWarnsThatAlertsWillNotArrive() {
        val state = BackgroundUiState(enabled = false, notificationsAllowed = false)
        assertEquals(SettingsWarning.ALERTS, settingsWarning(state, alertsOn = true))
        assertEquals(
            SettingsWarning.ALERTS,
            settingsWarning(state.copy(enabled = true), alertsOn = true),
        )
    }

    @Test
    fun backgroundUpdatesOnWithoutNotificationsWarnsThatTheReadingIsNotShown() {
        val state = BackgroundUiState(enabled = true, notificationsAllowed = false)
        assertEquals(SettingsWarning.READING, settingsWarning(state, alertsOn = false))
    }

    @Test
    fun noWarningWhenNothingNeedsNotifications() {
        val state = BackgroundUiState(enabled = false, notificationsAllowed = false)
        assertNull(settingsWarning(state, alertsOn = false))
    }

    @Test
    fun backgroundSummaryNamesOnOrOffAndWhatIsNotAllowed() {
        assertEquals(
            listOf(R.string.settings_background_on),
            backgroundSummaryRes(BackgroundUiState(enabled = true, notificationsAllowed = true)),
        )
        assertEquals(
            listOf(
                R.string.settings_background_off,
                R.string.settings_background_no_notifications,
                R.string.settings_background_no_exact_timing,
            ),
            backgroundSummaryRes(
                BackgroundUiState(enabled = false, notificationsAllowed = false, exactTimingAllowed = false),
            ),
        )
    }

    @Test
    fun parentRoutesLeadSectionBySectionToTheStartScreen() {
        assertNull(settingsParentRoute(SettingsRoute.LIST))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.INSULINS))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.RANGE_ALERTS))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.DATA_SOURCES))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.BACKGROUND))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.DISPLAY))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.APP))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.AI))
        assertEquals(SettingsRoute.INSULINS, settingsParentRoute(SettingsRoute.CATALOG))
        assertEquals(SettingsRoute.INSULINS, settingsParentRoute(SettingsRoute.SITES))
        assertEquals(SettingsRoute.INSULINS, settingsParentRoute(SettingsRoute.BASAL_SCHEDULE))
        assertEquals(SettingsRoute.APP, settingsParentRoute(SettingsRoute.ABOUT))
        assertEquals(SettingsRoute.APP, settingsParentRoute(SettingsRoute.ERROR_LOG))
        assertEquals(SettingsRoute.FOOD_AI, settingsParentRoute(SettingsRoute.AI, hasFoodAiSection = true))
        assertEquals(SettingsRoute.LIST, settingsParentRoute(SettingsRoute.FOOD_AI, hasFoodAiSection = true))
    }
}
