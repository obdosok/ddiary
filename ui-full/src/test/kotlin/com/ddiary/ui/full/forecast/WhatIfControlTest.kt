package com.ddiary.ui.full.forecast

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width as rectWidth
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartRangeBarActions
import com.ddiary.ui.chart.chartRangeBar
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
class WhatIfControlTest {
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
    private val homeShown = mutableStateOf(true)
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
                if (homeShown.value) Column { slot?.home?.iconRowControl?.invoke() }
            }
        }
        composeRule.waitForIdle()
    }

    private fun moveTo(step: Int) {
        composeRule.onNodeWithContentDescription(SLIDER).performSemanticsAction(SemanticsActions.SetProgress) {
            it(step.toFloat())
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MS)
        composeRule.waitForIdle()
    }

    private fun leaveAndReturnToHome() {
        homeShown.value = false
        composeRule.waitForIdle()
        homeShown.value = true
        composeRule.waitForIdle()
    }

    @Test
    fun theControlShowsTheLabelAndTheValueAtZeroWithNoOpenOrCloseControl() {
        show()

        composeRule.onNodeWithText("What if").assertExists()
        composeRule.onNodeWithText("0.0 U").assertExists()
        composeRule.onNodeWithContentDescription(SLIDER).assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..20f, 19))
        composeRule.onNodeWithText("Close").assertDoesNotExist()
        composeRule.onNodeWithText("What-if").assertDoesNotExist()
        assertEquals(0, model.step)
    }

    @Test
    fun theValueIsZeroAgainAfterLeavingHomeAndReturning() {
        show()
        moveTo(5)
        composeRule.onNodeWithText("2.5 U").assertExists()

        leaveAndReturnToHome()

        composeRule.onNodeWithText("0.0 U").assertExists()
        composeRule.onNodeWithContentDescription(SLIDER).assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..20f, 19))
        assertEquals(0, model.step)
        assertEquals<Any?>(state.value, model.simulated)
    }

    @Test
    fun valueZeroIsTheLiveForecastAndNeedsNoSimulation() {
        show()

        assertEquals<Any?>(state.value, model.simulated)
        assertEquals(emptyList(), simulator.requested)
    }

    @Test
    fun theSliderMapsToUnitsFromZeroToTenInHalfUnitSteps() {
        show()

        moveTo(1)
        moveTo(WHAT_IF_STEPS)

        assertEquals(listOf(0.5, 10.0), simulator.requested)
        composeRule.onNodeWithText("10.0 U").assertExists()
        assertNotEquals<Any?>(state.value, model.simulated)
        assertEquals(0.0, whatIfUnits(0))
        assertEquals(10.0, whatIfUnits(WHAT_IF_STEPS))
    }

    @Test
    fun homeAlwaysDrawsTheForecastWhileFullscreenFollowsTheForecastChip() {
        overlayOn = false
        show()

        assertNull(slot?.layer)
        assertEquals(0L, slot?.extendMs)
        assertNotNull(slot?.home?.layer)
        assertTrue((slot?.home?.extendMs ?: 0L) > 0L)
        assertNotNull(slot?.controls)
        assertNull(slot?.iconRowControl)
        assertNull(slot?.home?.controls)
        assertNotNull(slot?.home?.iconRowControl)
    }

    @Test
    fun noNodeOrAttributeKindDiffersBetweenValues() {
        show()
        val atZero = nodeShapes()
        moveTo(7)
        val atSeven = nodeShapes()
        moveTo(WHAT_IF_STEPS)
        val atTen = nodeShapes()

        assertEquals(atZero, atSeven)
        assertEquals(atZero, atTen)
    }

    private fun nodeShapes(): List<List<String>> = composeRule.onRoot().fetchSemanticsNode().let { root ->
        fun walk(node: SemanticsNode): List<List<String>> =
            listOf(node.config.map { it.key.name }.sorted()) + node.children.flatMap { walk(it) }
        walk(root)
    }

    @Test
    fun theControlNeverReachesAStoreAndTheStateHoldsNoStoreArgument() {
        show()
        moveTo(3)
        leaveAndReturnToHome()

        assertEquals(0, chipWrites)
        assertTrue(WhatIfViewModel::class.java.constructors.all { it.parameterCount == 0 })
        assertTrue(simulator.requested.all { it in 0.0..WHAT_IF_MAX_UNITS })
    }

    @Test
    fun theSliderIsGreyedAtZeroWithTheValueAndTheReasonInEveryStateWithoutAForecast() {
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
            val slider = composeRule.onNodeWithContentDescription(SLIDER)
            slider.assertIsNotEnabled()
            slider.assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..20f, 19))
            composeRule.onNodeWithText("0.0 U").assertExists()
            if (reason != null) {
                slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reason))
            }
        }
    }

    @Test
    fun theValueGoesBackToZeroWhenTheForecastGoesAway() {
        show()
        moveTo(6)

        state.value = ForecastUiState.Stale(30)
        composeRule.waitForIdle()
        state.value = forecastSuccess()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(SLIDER).assertIsEnabled()
        composeRule.onNodeWithText("0.0 U").assertExists()
        assertEquals(0, model.step)
    }

    @Test
    fun tappingTheLabelShowsTheNoteAndNothingElseChanges() {
        show()
        moveTo(2)

        composeRule.onNodeWithText("What if").performClick()

        composeRule.onNodeWithText("Simulation only. Nothing is saved.").assertExists()
        assertEquals(2, model.step)
        assertEquals(0, chipWrites)
    }

    @Test
    fun accessibilityDescriptionRangeLiveRegionAndTouchTargets() {
        show()

        composeRule.onNodeWithContentDescription(SLIDER).assertHeightIsAtLeast(44.dp)
        composeRule.onNodeWithText("What if").assertHeightIsAtLeast(0.dp)
        composeRule.onNodeWithText("0.0 U")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

        moveTo(1)
        composeRule.onNodeWithContentDescription(SLIDER).assertRangeInfoEquals(ProgressBarRangeInfo(1f, 0f..20f, 19))
        composeRule.onNodeWithText("0.5 U").assertExists()
        composeRule.onNodeWithContentDescription(SLIDER)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
    }

    @Test
    fun aRotationKeepsTheValueWhileHomeStaysOpen() {
        show()
        moveTo(4)

        composeRule.activityRule.scenario.recreate()
        show()

        composeRule.onNodeWithText("2.0 U").assertExists()
        assertEquals(4, model.step)
    }

    @Test
    fun atFontScale15TheValueStaysVisibleAndTheSliderNarrowsFirst() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                DdiaryTheme(darkTheme = false) {
                    val chip = ForecastChipControl(true) { chipWrites++ }
                    slot = rememberForecastChartSlot(
                        forecastSuccess(), chip, forecastFormatter, DisplayUnit.MG_DL, simulator,
                    )
                    Box(Modifier.width(360.dp)) {
                        chartRangeBar(
                            selectedSpan = null,
                            actions = ChartRangeBarActions(
                                onNow = {},
                                onJumpToDate = {},
                                onFullscreen = {},
                                leading = slot?.home?.iconRowControl,
                            ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val normal = composeRule.onNodeWithContentDescription(SLIDER).getBoundsInRoot().rectWidth

        fontScale = 1.5f
        composeRule.waitForIdle()

        composeRule.onNodeWithText("0.0 U").assertIsDisplayed()
        composeRule.onNodeWithText("What if").assertIsDisplayed()
        val scaled = composeRule.onNodeWithContentDescription(SLIDER)
        scaled.assertHeightIsAtLeast(44.dp)
        assertTrue(scaled.getBoundsInRoot().rectWidth <= normal)
        listOf("Back to now", "Go to date", "Full screen").forEach {
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed().assertHeightIsAtLeast(44.dp)
        }
    }

    private companion object {
        const val SLIDER = "Simulation, 0 to 10 units"
        const val SETTLE_MS = 500L
    }
}
