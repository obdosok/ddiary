package com.ddiary.ui.full.calibration

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val NBSP = " "

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalibrationCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyStateExplainsAndShowsNoListNorCorrection() {
        show(CalibrationUiState())
        composeRule.onNodeWithText("Meter calibration").assertIsDisplayed()
        composeRule.onNodeWithText("No fingerstick used yet. Fingersticks you log are compared with the sensor.")
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("Use for calibration").assertCountEquals(0)
    }

    @Test
    fun fingerSticksWithoutAUsedOneShowTheNoneYetLineAndTheList() {
        val rows = listOf(row(kind = CheckKind.PENDING))
        show(CalibrationUiState(model = CalibrationModel(fingersticks = rows)))
        composeRule.onNodeWithText("No fingerstick used yet. Fingersticks you log are compared with the sensor.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Waiting 15 min").assertIsDisplayed()
    }

    @Test
    fun settingOffShowsOnlyTheOffLine() {
        show(CalibrationUiState(model = withCorrection(enabled = false)))
        composeRule.onNodeWithText("Meter calibration is off · values use the factory scale").assertIsDisplayed()
        composeRule.onAllNodesWithText("Use for calibration").assertCountEquals(0)
        composeRule.onAllNodesWithText("Used −22").assertCountEquals(0)
    }

    @Test
    fun correctionCardShowsWhatWasAppliedAndTheFactoryValue() {
        show(CalibrationUiState(model = withCorrection()))
        composeRule.onNodeWithText(
            "Correction −22${NBSP}mg/dL now · from fingerstick at 14:05 · fades over the next hours",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Factory value now: 182").assertIsDisplayed()
        composeRule.onNodeWithText("14:05 · Meter 124 · Sensor 146").assertIsDisplayed()
        composeRule.onNodeWithText("Used −22").assertIsDisplayed()
    }

    @Test
    fun withoutAFactoryValueNowTheFactoryLineIsHidden() {
        show(CalibrationUiState(model = withCorrection(factoryNow = null)))
        composeRule.onAllNodesWithText("Factory value now: 182").assertCountEquals(0)
        composeRule.onAllNodesWithText("Factory value now", substring = true).assertCountEquals(0)
    }

    @Test
    fun mmolUnitShowsOneDecimalInTheCardAndTheList() {
        show(CalibrationUiState(model = withCorrection()), unit = DisplayUnit.MMOL_L)
        composeRule.onNodeWithText(
            "Correction −1.2${NBSP}mmol/L now · from fingerstick at 14:05 · fades over the next hours",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Factory value now: 10.1").assertIsDisplayed()
        composeRule.onNodeWithText("14:05 · Meter 6.9 · Sensor 8.1").assertIsDisplayed()
        composeRule.onNodeWithText("Used −1.2").assertIsDisplayed()
    }

    @Test
    fun everyStatusChipHasItsWords() {
        val texts = mapOf(
            CheckKind.PENDING to "Waiting 15 min",
            CheckKind.FAST_CHANGE to "Not used: fast change",
            CheckKind.NO_SENSOR_DATA to "Not used: no sensor data",
            CheckKind.TOO_FAR to "Not used: too far from sensor",
        )
        val state = mutableStateOf(CalibrationUiState())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                calibrationCard(state = state.value, unit = DisplayUnit.MG_DL, actions = CalibrationActions())
            }
        }
        texts.forEach { (kind, text) ->
            state.value = CalibrationUiState(model = withCorrection(rows = listOf(row(kind = kind))))
            composeRule.waitForIdle()
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
    }

    @Test
    fun excludedRowShowsExcludedAndItsSwitchIsOff() {
        show(CalibrationUiState(model = withCorrection(rows = listOf(row(excluded = true)))))
        composeRule.onNodeWithText("Excluded").assertIsDisplayed()
        composeRule.onNodeWithText("Use for calibration").assertIsOff()
    }

    @Test
    fun includedRowSwitchIsOnAndExcludesOnClick() {
        val changes = mutableListOf<Pair<String, Boolean>>()
        show(
            CalibrationUiState(model = withCorrection()),
            actions = CalibrationActions(onUseChanged = { id, use -> changes += id to use }),
        )
        composeRule.onNodeWithText("Use for calibration").assertIsOn().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("r1" to false), changes)
    }

    @Test
    fun excludedRowSwitchIncludesOnClick() {
        val changes = mutableListOf<Pair<String, Boolean>>()
        show(
            CalibrationUiState(model = withCorrection(rows = listOf(row(excluded = true)))),
            actions = CalibrationActions(onUseChanged = { id, use -> changes += id to use }),
        )
        composeRule.onNodeWithText("Use for calibration").performClick()
        assertEquals(listOf("r1" to true), changes)
    }

    @Test
    fun updatingRowShowsAProgressDotInsteadOfItsChipWhileTheRestStaysReadable() {
        val rows = listOf(row("r1"), row("r2", time = LocalTime.of(9, 30)))
        show(CalibrationUiState(model = withCorrection(rows = rows), updating = setOf("r1")))
        composeRule.onNodeWithTag("calibration-updating-r1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Used −22").assertCountEquals(1)
        composeRule.onNodeWithText("09:30 · Meter 124 · Sensor 146").assertIsDisplayed()
    }

    @Test
    fun rowOpensItsFingerstick() {
        val opened = mutableListOf<String>()
        show(
            CalibrationUiState(model = withCorrection()),
            actions = CalibrationActions(onOpenFingerstick = { opened += it }),
        )
        composeRule.onNodeWithText("14:05 · Meter 124 · Sensor 146").performClick()
        assertEquals(listOf("r1"), opened)
    }

    @Test
    fun rowReadsAsOneSentence() {
        show(CalibrationUiState(model = withCorrection()))
        composeRule.onNodeWithContentDescription(
            "Fingerstick 14:05, meter 124, sensor 146, used, correction minus 22",
        ).assertIsDisplayed()
    }

    @Test
    fun spokenRowForOtherStatusesAndAMissingFactoryValue() {
        val rows = listOf(
            row("a", kind = CheckKind.FAST_CHANGE),
            row("b", kind = CheckKind.PENDING).copy(factoryMgDl = null),
            row("c", excluded = true),
            row("d").copy(offsetMgDl = 5.0),
        )
        show(CalibrationUiState(model = withCorrection(rows = rows)))
        composeRule.onNodeWithContentDescription(
            "Fingerstick 14:05, meter 124, sensor 146, not used, fast change",
            substring = false,
        ).assertExists()
        composeRule.onNodeWithContentDescription("Fingerstick 14:05, meter 124, waiting 15 minutes").assertExists()
        composeRule.onNodeWithContentDescription("Fingerstick 14:05, meter 124, sensor 146, excluded").assertExists()
        composeRule.onNodeWithContentDescription(
            "Fingerstick 14:05, meter 124, sensor 146, used, correction plus 5",
        ).assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianTexts() {
        show(CalibrationUiState(model = withCorrection(rows = listOf(row(), row("r2", excluded = true)))))
        composeRule.onNodeWithText("Калибровка по глюкометру").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Поправка −22${NBSP}мг/дл сейчас · по замеру в 14:05 · затухает в ближайшие часы",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Заводское значение сейчас: 182").assertIsDisplayed()
        composeRule.onNodeWithText("Учтён −22").assertIsDisplayed()
        composeRule.onNodeWithText("Исключён").assertIsDisplayed()
        composeRule.onAllNodesWithText("Учитывать в калибровке").assertCountEquals(2)
    }

    private fun show(
        state: CalibrationUiState,
        actions: CalibrationActions = CalibrationActions(),
        unit: DisplayUnit = DisplayUnit.MG_DL,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { calibrationCard(state = state, unit = unit, actions = actions) }
        }
        composeRule.waitForIdle()
    }
}
