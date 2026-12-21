package com.ddiary.ui.full.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class AlertPickerDialogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theDialogListsTheOptionsWithTheCurrentOneSelected() {
        show(AlertPicker.LOW_REALERT, current = 20)

        composeRule.onNodeWithText("Off").assertIsDisplayed()
        composeRule.onNodeWithText("5 min").assertIsDisplayed()
        composeRule.onNodeWithText("60 min").assertIsDisplayed()
        composeRule.onNodeWithText("20 min").assertIsSelected()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun theNoDataPickerOffersNoOff() {
        show(AlertPicker.NO_DATA, current = 20)

        composeRule.onNodeWithText("Off").assertDoesNotExist()
        composeRule.onNodeWithText("15 min").assertIsDisplayed()
    }

    @Test
    fun theHighPickersUseAtOnceAndHours() {
        show(AlertPicker.HIGH_DELAY, current = 0)
        composeRule.onNodeWithText("At once").assertIsSelected()
    }

    @Test
    fun theHighRealertPickerShowsHours() {
        show(AlertPicker.HIGH_REALERT, current = null)

        composeRule.onNodeWithText("Off").assertIsSelected()
        composeRule.onNodeWithText("1 h").assertIsDisplayed()
        composeRule.onNodeWithText("3 h").assertIsDisplayed()
    }

    @Test
    fun theSoundPickerOffersSoundAndVibrationOnly() {
        show(AlertPicker.SOUND, current = 1)

        composeRule.onNodeWithText("Sound and vibration").assertIsDisplayed()
        composeRule.onNodeWithText("Vibration only").assertIsSelected()
    }

    @Test
    fun choosingAnOptionReportsItAndCancelReportsCancel() {
        val chosen = mutableListOf<Int?>()
        var cancelled = 0
        show(
            AlertPicker.LOW_REALERT,
            current = 20,
            actions = GlucoseAlertSettingsActions(
                onPickerChosen = { chosen += it },
                onPickerCancel = { cancelled += 1 },
            ),
        )

        composeRule.onNodeWithText("Off").performClick()
        composeRule.onNodeWithText("45 min").performClick()
        composeRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf(null, 45), chosen)
        assertEquals(1, cancelled)
    }

    private fun show(
        picker: AlertPicker,
        current: Int?,
        actions: GlucoseAlertSettingsActions = GlucoseAlertSettingsActions(),
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { alertPickerDialogContent(picker, current, actions) }
        }
        composeRule.waitForIdle()
    }
}
