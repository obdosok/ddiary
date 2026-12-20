package com.ddiary.ui.full.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AlertSettings
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlucoseAlertSettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theDefaultsShowEveryRowWithItsStoredValue() {
        show(GlucoseAlertSettingsUiState())

        composeRule.onNodeWithText("Low alert").assertIsOn()
        composeRule.onNodeWithText("Below 70 mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("Alert again if still low").assertTextContains("20 min")
        composeRule.onNodeWithText("Pause after a carb").assertIsOn()
        composeRule.onNodeWithText("Pause after a carb, minutes").assertTextContains("20 min")
        composeRule.onNodeWithText("Alarm if low for").assertTextContains("25 min")
        composeRule.onNodeWithText("High alert").assertIsOff()
        composeRule.onNodeWithText("Above 180 mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("No glucose data").assertTextContains("20 min")
        composeRule.onNodeWithText("Alert sound").assertTextContains("Sound and vibration")
        composeRule.onNodeWithText("Not allowed").assertIsDisplayed()
    }

    @Test
    fun theBoundsFollowTheGlobalUnit() {
        show(GlucoseAlertSettingsUiState(), unit = DisplayUnit.MMOL_L)

        composeRule.onNodeWithText("Below 3.9 mmol/L").assertIsDisplayed()
        composeRule.onNodeWithText("Above 10.0 mmol/L").assertIsDisplayed()
    }

    @Test
    fun highPickersAppearOnlyWhileTheHighSwitchIsOn() {
        show(GlucoseAlertSettingsUiState())

        composeRule.onNodeWithText("Alert only after").assertDoesNotExist()
        composeRule.onNodeWithText("Alert again if still high").assertDoesNotExist()
    }

    @Test
    fun highPickersShowTheirValuesWhenTheHighSwitchIsOn() {
        show(GlucoseAlertSettingsUiState(settings = AlertSettings(highEnabled = true, highRealertMinutes = 120)))

        composeRule.onNodeWithText("High alert").assertIsOn()
        composeRule.onNodeWithText("Alert only after").assertTextContains("At once")
        composeRule.onNodeWithText("Alert again if still high").assertTextContains("2 h")
    }

    @Test
    fun lowPickersAreHiddenWhileTheLowSwitchIsOff() {
        show(GlucoseAlertSettingsUiState(settings = AlertSettings(lowEnabled = false)))

        composeRule.onNodeWithText("Alert again if still low").assertDoesNotExist()
        composeRule.onNodeWithText("Pause after a carb").assertDoesNotExist()
        composeRule.onNodeWithText("Alarm if low for").assertDoesNotExist()
    }

    @Test
    fun theRescueMinutesAreHiddenWhileThePauseSwitchIsOff() {
        show(GlucoseAlertSettingsUiState(settings = AlertSettings(rescuePauseMinutes = null)))

        composeRule.onNodeWithText("Pause after a carb").assertIsOff()
        composeRule.onNodeWithText("Pause after a carb, minutes").assertDoesNotExist()
        composeRule.onNodeWithText("Alarm if low for").assertIsDisplayed()
    }

    @Test
    fun theNoDataRowIsAPickerWithANoteThatItCannotBeTurnedOff() {
        show(GlucoseAlertSettingsUiState())

        composeRule.onNodeWithText("No glucose data").assertHasClickAction()
        composeRule.onNodeWithText("This alert can't be turned off").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun switchesAndPickerRowsForwardTheirActions() {
        var low: Boolean? = null
        var rescue: Boolean? = null
        var picked: AlertPicker? = null
        show(
            GlucoseAlertSettingsUiState(),
            actions = GlucoseAlertSettingsActions(
                onLowEnabledChanged = { low = it },
                onRescuePauseEnabledChanged = { rescue = it },
                onPickerOpen = { picked = it },
            ),
        )

        composeRule.onNodeWithText("Low alert").performClick()
        composeRule.onNodeWithText("Pause after a carb").performClick()
        composeRule.onNodeWithText("Alarm if low for").performClick()

        assertEquals(false, low)
        assertEquals(false, rescue)
        assertEquals(AlertPicker.PERSISTENT_LOW, picked)
    }

    @Test
    fun rowsAreAtLeast48dpHigh() {
        show(GlucoseAlertSettingsUiState())

        composeRule.onNodeWithText("Low alert").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Alarm if low for").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Alert sound").performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun noBannersShowWhenEverythingIsOn() {
        show(GlucoseAlertSettingsUiState())

        composeRule.onNodeWithText("Alerts need Background updates").assertDoesNotExist()
        composeRule.onNodeWithText("Notifications are off for ddiary, so alerts can't be shown").assertDoesNotExist()
    }

    @Test
    fun theBannersAreAnnouncedPolitelyAndTheirButtonsForwardTheActions() {
        var notifications = 0
        var background = 0
        show(
            GlucoseAlertSettingsUiState(),
            status = AlertSystemStatus(notificationsOff = true, backgroundUpdatesOff = true),
            actions = GlucoseAlertSettingsActions(
                onOpenNotificationSettings = { notifications += 1 },
                onTurnOnBackgroundUpdates = { background += 1 },
            ),
        )

        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        composeRule.onNodeWithText("Notifications are off for ddiary, so alerts can't be shown").assert(polite)
        composeRule.onNodeWithText("Alerts need Background updates").assert(polite)
        composeRule.onNodeWithText("Turn on").performClick()
        composeRule.onAllNodesWithText("Open settings")[0].performClick()
        assertEquals(1, background)
        assertEquals(1, notifications)
    }

    @Test
    fun theDndStatusIsTextAndItsButtonOpensTheSystemScreen() {
        var opened = 0
        show(
            GlucoseAlertSettingsUiState(),
            status = AlertSystemStatus(dndAllowed = true),
            actions = GlucoseAlertSettingsActions(onOpenDndSettings = { opened += 1 }),
        )

        composeRule.onNodeWithText("Allowed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open settings").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun aSaveFailureShowsTheSharedMessageInALiveRegion() {
        show(GlucoseAlertSettingsUiState(saveFailed = true))

        composeRule.onNodeWithText("Couldn't save the setting.")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun theRowShowsTheLowAndHighSummary() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { glucoseAlertsRow(lowEnabled = true, highEnabled = false, onClick = {}) }
        }

        composeRule.onNodeWithText("Glucose alerts")
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertTextContains("low: on · high: off")
    }

    private fun show(
        state: GlucoseAlertSettingsUiState,
        status: AlertSystemStatus = AlertSystemStatus(),
        actions: GlucoseAlertSettingsActions = GlucoseAlertSettingsActions(),
        unit: DisplayUnit = DisplayUnit.MG_DL,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseAlertSettingsScreen(state, status, actions, unit, PaddingValues(0.dp))
            }
        }
        composeRule.waitForIdle()
    }
}
