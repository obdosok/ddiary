package com.ddiary.ui.full.calibration

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class CalibrationSettingSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sectionShowsTheSwitchOnByDefaultAndAsksBeforeTurningOff() {
        val changes = mutableListOf<Boolean>()
        show(CalibrationUiState(), CalibrationActions(onSettingChanged = { changes += it }))
        composeRule.onNodeWithText("Sensor").assertIsDisplayed()
        composeRule.onNodeWithText("Meter calibration").assertIsOn().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(false), changes)
    }

    @Test
    fun offSwitchTurnsOn() {
        val changes = mutableListOf<Boolean>()
        show(
            CalibrationUiState(model = CalibrationModel(enabled = false)),
            CalibrationActions(onSettingChanged = { changes += it }),
        )
        composeRule.onNodeWithText("Meter calibration").assertIsOff().performClick()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun offDialogShowsItsTextAndBothActions() {
        var confirmed = 0
        var dismissed = 0
        show(
            CalibrationUiState(offDialog = true),
            CalibrationActions(onOffConfirm = { confirmed += 1 }, onOffDismiss = { dismissed += 1 }),
        )
        composeRule.onNodeWithText(
            "Values of this sensor go back to the factory scale. Fingersticks stay in your diary.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Turn off").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, dismissed)
        assertEquals(1, confirmed)
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianTexts() {
        show(CalibrationUiState(offDialog = true), CalibrationActions())
        composeRule.onNodeWithText("Сенсор").assertIsDisplayed()
        composeRule.onAllNodesWithText("Калибровка по глюкометру").assertCountEquals(2)
        composeRule.onNodeWithText(
            "Значения этого сенсора вернутся к заводской шкале. Замеры останутся в дневнике.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Выключить").assertIsDisplayed()
    }

    private fun show(state: CalibrationUiState, actions: CalibrationActions) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { calibrationSettingSection(state = state, actions = actions) }
        }
        composeRule.waitForIdle()
    }
}
