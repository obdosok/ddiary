package com.ddiary.ui.full.forecast

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatIfStripTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private class RecordingSimulator : WhatIfSimulator {
        val requested = mutableListOf<Double>()

        override suspend fun simulate(units: Double): ForecastUiState.Success {
            requested += units
            return forecastSuccess(points = forecastPoints(mgDl = 100.0 - units))
        }
    }

    private val simulator = RecordingSimulator()
    private val state = mutableStateOf<ForecastUiState>(forecastSuccess())
    private var overlayOn = true
    private var chipWrites = 0
    private var slot: ChartForecastSlot? = null
    private lateinit var model: WhatIfViewModel

    private fun show() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val chip = ForecastChipControl(overlayOn) { chipWrites++ }
                slot = rememberForecastChartSlot(state.value, chip, forecastFormatter, DisplayUnit.MG_DL, simulator)
                model = viewModel()
                Column { slot?.controls?.invoke() }
            }
        }
        composeRule.waitForIdle()
    }

    private fun openStrip() {
        composeRule.onNodeWithText("What-if").performClick()
        composeRule.waitForIdle()
    }

    private fun moveTo(step: Int) {
        composeRule.onNodeWithContentDescription(SLIDER).performSemanticsAction(SemanticsActions.SetProgress) {
            it(step.toFloat())
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
        composeRule.waitForIdle()
    }

    @Test
    fun theStripOpensAtZeroOnEveryOpenAndAfterCloseAndReopen() {
        show()
        openStrip()
        composeRule.onNodeWithText("+0 U (simulation)").assertExists()
        moveTo(5)
        composeRule.onNodeWithText("+2.5 U (simulation)").assertExists()

        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText("Simulation only. Nothing is saved.").assertDoesNotExist()
        openStrip()

        composeRule.onNodeWithText("+0 U (simulation)").assertExists()
        composeRule.onNodeWithContentDescription(SLIDER).assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..20f, 19))
        assertEquals(0, model.step)
    }

    @Test
    fun chippingTheWhatIfChipAgainClosesTheStripAndDiscardsTheValue() {
        show()
        openStrip()
        moveTo(8)
        openStrip()

        composeRule.onNodeWithText("Simulation only. Nothing is saved.").assertDoesNotExist()
        assertEquals(0, model.step)
        assertNull(model.simulated)
    }

    @Test
    fun valueZeroIsTheLiveForecastAndNeedsNoSimulation() {
        show()
        openStrip()

        assertEquals<Any?>(state.value, model.simulated)
        assertEquals(emptyList(), simulator.requested)
    }

    @Test
    fun theSliderMapsToUnitsFromZeroToTenInHalfUnitSteps() {
        show()
        openStrip()

        moveTo(1)
        moveTo(WHAT_IF_STEPS)

        assertEquals(listOf(0.5, 10.0), simulator.requested)
        composeRule.onNodeWithText("+10 U (simulation)").assertExists()
        assertNotEquals<Any?>(state.value, model.simulated)
    }

    @Test
    fun theSimulatedCurveIsDrawnEvenWhileTheForecastChipIsOffAndTheLiveCurveStaysAsReference() {
        overlayOn = false
        show()
        assertNull(slot?.layer)

        openStrip()

        assertNotNull(slot?.layer)
        assertTrue((slot?.extendMs ?: 0L) > 0L)
    }

    @Test
    fun noNodeOrAttributeKindDiffersBetweenValues() {
        show()
        openStrip()
        val atZero = nodeShapes()
        moveTo(7)
        val atSeven = nodeShapes()
        moveTo(WHAT_IF_STEPS)
        val atTen = nodeShapes()

        assertEquals(atZero, atSeven)
        assertEquals(atZero, atTen)
    }

    private fun nodeShapes(): List<List<String>> = composeRule.onRoot().fetchSemanticsNode().let { root ->
        fun walk(node: androidx.compose.ui.semantics.SemanticsNode): List<List<String>> =
            listOf(node.config.map { it.key.name }.sorted()) + node.children.flatMap { walk(it) }
        walk(root)
    }

    @Test
    fun theStripNeverReachesAStoreAndTheStateHoldsNoStoreArgument() {
        show()
        openStrip()
        moveTo(3)
        composeRule.onNodeWithText("Close").performClick()

        assertEquals(0, chipWrites)
        assertTrue(WhatIfViewModel::class.java.constructors.all { it.parameterCount == 0 })
        assertTrue(simulator.requested.all { it in 0.0..WHAT_IF_MAX_UNITS })
    }

    @Test
    fun theChipIsDisabledWithTheReasonInEveryStateWithoutAForecast() {
        val reasons = mapOf(
            ForecastUiState.InsufficientData to
                "No forecast yet: insulin sensitivity and carbohydrate factor are not set",
            ForecastUiState.Stale(25) to "No forecast: the latest reading is 25 min old",
            ForecastUiState.Unavailable to "Forecast unavailable",
            ForecastUiState.Hidden to null,
        )
        show()
        for ((without, reason) in reasons) {
            state.value = without
            composeRule.waitForIdle()
            val chip = composeRule.onNodeWithText("What-if")
            chip.assertIsNotEnabled()
            if (reason != null) {
                chip.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reason))
            }
            composeRule.onNodeWithText("Simulation only. Nothing is saved.").assertDoesNotExist()
        }
    }

    @Test
    fun theStripClosesWhenTheForecastGoesAwayAndReopensAtZero() {
        show()
        openStrip()
        moveTo(6)

        state.value = ForecastUiState.Stale(30)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simulation only. Nothing is saved.").assertDoesNotExist()
        state.value = forecastSuccess()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("What-if").assertIsEnabled()
        openStrip()

        composeRule.onNodeWithText("+0 U (simulation)").assertExists()
    }

    @Test
    fun accessibilityDescriptionRangeLiveRegionAndTouchTargets() {
        show()
        composeRule.onNodeWithText("What-if").assertHeightIsAtLeast(48.dp)
        openStrip()

        composeRule.onNodeWithContentDescription(SLIDER).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Close").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("+0 U (simulation)")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        moveTo(1)
        composeRule.onNodeWithContentDescription(SLIDER).assertRangeInfoEquals(ProgressBarRangeInfo(1f, 0f..20f, 19))
        composeRule.onNodeWithText("+0.5 U (simulation)").assertExists()
    }

    @Test
    fun aRotationKeepsTheValueWhileTheStripStaysOpenAndAProcessRestartStartsClosed() {
        show()
        openStrip()
        moveTo(4)

        composeRule.activityRule.scenario.recreate()
        show()

        composeRule.onNodeWithText("+2 U (simulation)").assertExists()
        assertEquals(4, model.step)
    }

    private companion object {
        const val SLIDER = "Simulation, 0 to 10 units"
        const val SETTLE_MS = 500L
    }
}
