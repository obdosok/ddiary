package com.ddiary.ui.full.model

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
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
class ModelParametersDialogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = ModelParametersActions(
        onTextChanged = { calls += "text $it" },
        onDurationChanged = { calls += "duration $it" },
        onSave = { calls += "save" },
        onClearOrUseDefault = { calls += "clear" },
        onCancel = { calls += "cancel" },
    )

    private fun show(dialog: ModelDialogState, model: ModelParametersModel = sampleModel) {
        composeRule.setContent { DdiaryTheme { modelParametersDialogContent(dialog, model, actions) } }
    }

    private fun weight(text: String = "70", unit: DisplayUnit = DisplayUnit.MG_DL) =
        ModelDialogState(ModelDialogTarget.Weight, unit, text = text)

    @Test
    fun weightDialogHasClearCancelAndSave() {
        show(weight())
        composeRule.onNodeWithText("Clear").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Save").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("clear", "cancel", "save"), calls)
        composeRule.onAllNodesWithText("Default now", substring = true).assertCountEquals(0)
    }

    @Test
    fun typingInTheWeightFieldReportsTheText() {
        show(weight(text = "70"))
        composeRule.onNodeWithText("kg").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performTextInput("71")
        assertEquals(listOf("text 7170"), calls)
    }

    @Test
    fun weightErrorShowsTheRangeMessage() {
        show(weight("19.9").copy(error = ModelFieldError.WEIGHT_RANGE))
        composeRule.onNodeWithText("Enter 20–300 kg").assertIsDisplayed()
    }

    @Test
    fun isfDialogShowsTheDefaultNowLineAndUseDefault() {
        show(ModelDialogState(ModelDialogTarget.Isf, DisplayUnit.MG_DL))
        composeRule.onNodeWithText("Default now: 40 mg/dL per U").assertIsDisplayed()
        composeRule.onNodeWithText("Use default").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(listOf("clear", "cancel", "save"), calls)
    }

    @Test
    fun isfDialogInMmolLShowsTheUnitAndTheConvertedDefault() {
        show(ModelDialogState(ModelDialogTarget.Isf, DisplayUnit.MMOL_L, text = "2.5"))
        composeRule.onNodeWithText("Default now: 2.2 mmol/L per U").assertIsDisplayed()
        composeRule.onNodeWithText("2.5").assertIsDisplayed()
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed()
    }

    @Test
    fun carbFactorDialogShowsNoDefaultNowWithoutOne() {
        show(
            ModelDialogState(ModelDialogTarget.CarbFactor, DisplayUnit.MG_DL),
            sampleModel.copy(carbFactor = null, carbFactorDefaultMgDl = null),
        )
        composeRule.onNodeWithText("No default now").assertIsDisplayed()
    }

    @Test
    fun valueErrorShowsTheAboveZeroMessage() {
        show(
            ModelDialogState(
                ModelDialogTarget.CarbFactor,
                DisplayUnit.MG_DL,
                text = "0",
                error = ModelFieldError.NOT_POSITIVE,
            ),
        )
        composeRule.onNodeWithText("Enter a number above 0").assertIsDisplayed()
    }

    @Test
    fun timingDialogHasTwoFieldsTheDefaultAndItsMessages() {
        show(
            ModelDialogState(
                target = ModelDialogTarget.Timing("fiasp"),
                unit = DisplayUnit.MG_DL,
                text = "150",
                durationText = "300",
                durationError = ModelFieldError.TIMING_ORDER,
            ),
        )
        composeRule.onNodeWithText("Peak, min").assertIsDisplayed()
        composeRule.onNodeWithText("Duration, min").assertIsDisplayed()
        composeRule.onNodeWithText("The peak must be less than half the duration").assertIsDisplayed()
        composeRule.onNodeWithText("Default now: peak 55 min · duration 5 h").assertIsDisplayed()
        composeRule.onNodeWithText("Use default").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(listOf("clear", "cancel", "save"), calls)
    }

    @Test
    fun aSaveFailureShowsTheMessageAndKeepsTheInput() {
        show(weight("72").copy(saveFailed = true))
        composeRule.onNodeWithText("Could not save — try again").assertIsDisplayed()
        composeRule.onNodeWithText("72").assertIsDisplayed()
    }

    @Test
    fun whileSavingTheButtonsAreDisabled() {
        show(weight().copy(saving = true))
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        composeRule.onNodeWithText("Cancel").assertIsNotEnabled()
        composeRule.onNodeWithText("Clear").assertIsNotEnabled()
    }

    @Test
    fun solidRateDialogShowsTheUnitTheDefaultNowLineAndUseDefault() {
        show(ModelDialogState(ModelDialogTarget.Emptying(EmptyingKind.SOLID_RATE), DisplayUnit.MG_DL, text = "150"))
        composeRule.onAllNodesWithText("Stomach emptying, solid").assertCountEquals(2)
        composeRule.onNodeWithText("kcal/h").assertIsDisplayed()
        composeRule.onNodeWithText("Default now: 120 kcal/h").assertIsDisplayed()
        composeRule.onNodeWithText("Use default").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(listOf("clear", "cancel", "save"), calls)
    }

    @Test
    fun lagDialogShowsMinutesAndEachRangeMessage() {
        show(
            ModelDialogState(
                ModelDialogTarget.Emptying(EmptyingKind.SOLID_LAG),
                DisplayUnit.MG_DL,
                text = "200",
                error = ModelFieldError.SOLID_LAG_RANGE,
            ),
        )
        composeRule.onAllNodesWithText("Solid start delay").assertCountEquals(2)
        composeRule.onNodeWithText("Default now: 30 min").assertIsDisplayed()
        composeRule.onNodeWithText("Enter a whole number from 0 to 120").assertIsDisplayed()
    }

    @Test
    fun theRateDialogsShowTheirRangeMessages() {
        show(
            ModelDialogState(
                ModelDialogTarget.Emptying(EmptyingKind.LIQUID_RATE),
                DisplayUnit.MG_DL,
                text = "700",
                error = ModelFieldError.LIQUID_RATE_RANGE,
            ),
        )
        composeRule.onNodeWithText("Enter a whole number from 30 to 600").assertIsDisplayed()
    }
}
