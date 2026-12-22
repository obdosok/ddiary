package com.ddiary.ui.full.model

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

private const val CAVEAT =
    "These values are used only for the forecast and What-if. They are estimates, not treatment settings. " +
        "A shorter insulin duration can miss a late low."

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModelParametersScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: ModelParametersUiState,
        unit: DisplayUnit = DisplayUnit.MG_DL,
        actions: ModelParametersActions = ModelParametersActions(),
    ) {
        composeRule.setContent { DdiaryTheme { modelParametersScreen(state, unit, actions) } }
    }

    private fun loaded(model: ModelParametersModel = sampleModel) = ModelParametersUiState(model = model)

    @Test
    fun defaultsShowTheirValuesAndOriginLines() {
        show(loaded())
        composeRule.onNodeWithText("Model parameters").assertIsDisplayed()
        composeRule.onNodeWithText(CAVEAT).assertIsDisplayed()
        composeRule.onNodeWithText("80.0 kg").assertIsDisplayed()
        composeRule.onNodeWithText("40 mg/dL per U").assertIsDisplayed()
        composeRule.onNodeWithText("Default: from your logged insulin, last 7 days").assertIsDisplayed()
        composeRule.onNodeWithText("3 mg/dL per g").assertIsDisplayed()
        composeRule.onNodeWithText("Default: from body weight").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
        composeRule.onNodeWithText("peak 55 min · duration 5 h").assertIsDisplayed()
        composeRule.onNodeWithText("Default for this insulin").assertIsDisplayed()
        composeRule.onAllNodesWithText("Without a carb factor the forecast shows no effect of carbs.")
            .assertCountEquals(0)
    }

    @Test
    fun emptyingRowsShowTheirValuesAndDefaultOriginsAfterTheCarbFactor() {
        show(loaded())
        composeRule.onNodeWithText("Stomach emptying, solid").assertIsDisplayed()
        composeRule.onNodeWithText("120 kcal/h").assertIsDisplayed()
        composeRule.onNodeWithText("Stomach emptying, liquid").assertIsDisplayed()
        composeRule.onNodeWithText("180 kcal/h").assertIsDisplayed()
        composeRule.onNodeWithText("Solid start delay").assertIsDisplayed()
        composeRule.onNodeWithText("30 min").assertIsDisplayed()
        composeRule.onAllNodesWithText("Default: population estimate").assertCountEquals(3)
    }

    @Test
    fun manualEmptyingValuesShowTheManualOriginAndTheirValue() {
        val model = sampleModel.copy(
            solidRate = CoefficientRow(150.0, 120.0, ModelOrigin.MANUAL),
            solidLag = CoefficientRow(0.0, 30.0, ModelOrigin.MANUAL),
        )
        show(loaded(model))
        composeRule.onNodeWithText("150 kcal/h").assertIsDisplayed()
        composeRule.onNodeWithText("0 min").assertIsDisplayed()
        composeRule.onAllNodesWithText("Manual").assertCountEquals(2)
        composeRule.onAllNodesWithText("Default: population estimate").assertCountEquals(1)
    }

    @Test
    fun emptyingRowsOpenTheirDialogs() {
        val opened = mutableListOf<EmptyingKind>()
        show(loaded(), actions = ModelParametersActions(onEmptyingClick = { opened += it }))
        composeRule.onNodeWithText("Stomach emptying, solid").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Stomach emptying, liquid").performClick()
        composeRule.onNodeWithText("Solid start delay").performClick()
        assertEquals(EmptyingKind.entries.toList(), opened)
    }

    @Test
    fun manualValuesShowTheManualOrigin() {
        val model = sampleModel.copy(
            isf = ResolvedValue(45.0, ModelOrigin.MANUAL),
            carbFactor = ResolvedValue(5.0, ModelOrigin.MANUAL),
            timings = listOf(
                sampleTiming.copy(peakMinutes = 60.0, durationMinutes = 270.0, origin = ModelOrigin.MANUAL),
            ),
        )
        show(loaded(model))
        composeRule.onAllNodesWithText("Manual").assertCountEquals(3)
        composeRule.onNodeWithText("peak 60 min · duration 4 h 30 min").assertIsDisplayed()
        composeRule.onAllNodesWithText("Default for this insulin").assertCountEquals(0)
    }

    @Test
    fun noValuesShowTheNoValueLinesAndTheNoCarbFactorNotice() {
        val model = sampleModel.copy(bodyWeightKg = null, isf = null, carbFactor = null)
        show(loaded(model))
        composeRule.onAllNodesWithText("Not set").assertCountEquals(1)
        composeRule.onNodeWithText("No value: needs 3 days of logged insulin").assertIsDisplayed()
        composeRule.onNodeWithText("No value: enter body weight or a carb factor").assertIsDisplayed()
        composeRule.onNodeWithText("Without a carb factor the forecast shows no effect of carbs.").assertIsDisplayed()
        composeRule.onNodeWithText(CAVEAT).assertIsDisplayed()
    }

    @Test
    fun mmolLShowsOneDecimalForIsfAndTwoForTheCarbFactor() {
        show(loaded(), DisplayUnit.MMOL_L)
        composeRule.onNodeWithText("2.2 mmol/L per U").assertIsDisplayed()
        composeRule.onNodeWithText("0.19 mmol/L per g").assertIsDisplayed()
    }

    @Test
    fun loadingShowsPlaceholderRowsAndTheCaveat() {
        show(ModelParametersUiState())
        composeRule.onNodeWithText(CAVEAT).assertIsDisplayed()
        composeRule.onAllNodesWithText("—").assertCountEquals(3)
    }

    @Test
    fun loadFailureShowsTheMessageAndRetry() {
        var retries = 0
        show(ModelParametersUiState(loadFailed = true), actions = ModelParametersActions(onRetry = { retries += 1 }))
        composeRule.onNodeWithText("Could not load model parameters — try again").assertIsDisplayed()
        composeRule.onNodeWithText(CAVEAT).assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun rowsOpenTheirDialogs() {
        val opened = mutableListOf<String>()
        show(
            loaded(),
            actions = ModelParametersActions(
                onWeightClick = { opened += "weight" },
                onIsfClick = { opened += "isf" },
                onCarbFactorClick = { opened += "carb" },
                onTimingClick = { opened += it },
            ),
        )
        composeRule.onNodeWithText("Body weight").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("ISF").performClick()
        composeRule.onNodeWithText("Carb factor").performClick()
        composeRule.onNodeWithText("Fiasp").performClick()
        assertEquals(listOf("weight", "isf", "carb", "fiasp"), opened)
    }

    @Test
    fun nothingOnTheScreenSuggestsAValue() {
        show(loaded())
        for (word in listOf("recommend", "Recommend", "best", "dose", "Dose", "fitted", "typical", "normal")) {
            composeRule.onAllNodesWithText(word, substring = true).assertCountEquals(0)
        }
    }
}
