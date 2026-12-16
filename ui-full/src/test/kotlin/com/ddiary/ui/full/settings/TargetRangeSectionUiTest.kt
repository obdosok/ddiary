package com.ddiary.ui.full.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TargetRangeSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rowShowsTheCurrentRangeInMgDl() {
        showSection()
        composeRule.onNodeWithText("Full edition").assertIsDisplayed()
        composeRule.onNodeWithText("Target range")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertTextContains("70–180 mg/dL")
    }

    @Test
    fun rowShowsTheCurrentRangeInMmolL() {
        showSection(displayUnit = DisplayUnit.MMOL_L)
        composeRule.onNodeWithText("Target range")
            .assertIsDisplayed()
            .assertTextContains("3.9–10.0 mmol/L")
    }

    @Test
    fun tappingTheRowAsksTheStateHolderToOpenTheDialog() {
        var opened = 0
        showSection(onOpen = { opened += 1 })

        composeRule.onNodeWithText("Target range").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun theDialogOpensPrefilledFromTheCurrentRange() {
        showDialog()

        composeRule.onNodeWithText("Target range").assertIsDisplayed()
        composeRule.onNodeWithText("Low").assertIsDisplayed()
        composeRule.onNodeWithText("High").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction())[0].assertTextContains("70")
        composeRule.onAllNodes(hasSetTextAction())[1].assertTextContains("180")
        composeRule.onNodeWithText(
            "Used for the chart colours and time in range. Your own choice, not a recommendation.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Reset to 70–180\u00A0mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Cancel").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun boundMissingAndOrderErrorsKeepSaveDisabled() {
        showDialog()
        val low = composeRule.onAllNodes(hasSetTextAction())[0]
        val high = composeRule.onAllNodes(hasSetTextAction())[1]

        low.performTextReplacement("")
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        composeRule.onNodeWithText("Enter a value from 30 to 500").assertDoesNotExist()

        low.performTextReplacement("20")
        composeRule.onNodeWithText("Enter a value from 30 to 500")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        low.performTextReplacement("70")
        high.performTextReplacement("600")
        composeRule.onNodeWithText("Enter a value from 30 to 500").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        high.performTextReplacement("200")
        low.performTextReplacement("250")
        composeRule.onNodeWithText("Low must be below High")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        low.performTextReplacement("90")
        composeRule.onNodeWithText("Low must be below High").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun nonBlankUnparseableBoundsShowTheBoundsError() {
        showDialog()
        val low = composeRule.onAllNodes(hasSetTextAction())[0]

        low.performTextReplacement("abc")
        composeRule.onNodeWithText("Enter a value from 30 to 500").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        low.performTextReplacement("0")
        composeRule.onNodeWithText("Enter a value from 30 to 500").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun blankFieldShowsNoBoundsErrorAndKeepsSaveDisabled() {
        showDialog()
        val low = composeRule.onAllNodes(hasSetTextAction())[0]

        low.performTextReplacement("")
        composeRule.onNodeWithText("Enter a value from 30 to 500").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun theBoundErrorShowsTheMmolLMinAndMax() {
        showDialog(displayUnit = DisplayUnit.MMOL_L)

        composeRule.onAllNodes(hasSetTextAction())[1].performTextReplacement("30")
        composeRule.onNodeWithText("Enter a value from 1.7 to 27.8").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun resetFillsTheDefaultsAndCancelClosesWithoutSaving() {
        val harness = TargetRangeHarness()
        showDialog(harness = harness)
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("90")

        composeRule.onNodeWithText("Reset to 70–180\u00A0mg/dL").performClick()

        composeRule.onAllNodes(hasSetTextAction())[0].assertTextContains("70")
        composeRule.onAllNodes(hasSetTextAction())[1].assertTextContains("180")
        assertTrue(harness.store.saved.isEmpty())

        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Low").assertDoesNotExist()
        assertTrue(harness.store.saved.isEmpty())
    }

    @Test
    fun savingValidValuesClosesTheDialog() {
        val harness = TargetRangeHarness()
        showDialog(harness = harness)
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("80")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextReplacement("140")

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { harness.store.saved.size == 1 }

        composeRule.onNodeWithText("Low").assertDoesNotExist()
        val saved = harness.store.saved.single()
        assertEquals(80.0, saved.low.mgDl)
        assertEquals(140.0, saved.high.mgDl)
    }

    @Test
    fun saveFailureKeepsTheTypedValuesAndShowsTheError() {
        val harness = TargetRangeHarness()
        harness.store.failure = IllegalStateException("disk full")
        showDialog(harness = harness)
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("90")

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { harness.logger.records.isNotEmpty() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Couldn't save the range.")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onAllNodes(hasSetTextAction())[0].assertTextContains("90")
        composeRule.onAllNodes(hasSetTextAction())[1].assertTextContains("180")
        composeRule.onNodeWithText("Save").assertIsEnabled()
        assertTrue(harness.store.saved.isEmpty())
    }

    @Test
    fun savingDisablesTheFieldsAndTheDismissActions() {
        val harness = TargetRangeHarness()
        harness.store.saveGate = kotlinx.coroutines.CompletableDeferred()
        showDialog(harness = harness)

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { harness.store.attempts == 1 }

        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        composeRule.onNodeWithText("Cancel").assertIsNotEnabled()
        composeRule.onNodeWithText("Low").assertIsNotEnabled()
        composeRule.onNodeWithText("Low").assertIsDisplayed()

        harness.store.saveGate?.complete(Unit)
    }

    private fun showSection(
        harness: TargetRangeHarness = TargetRangeHarness(),
        displayUnit: DisplayUnit = DisplayUnit.MG_DL,
        onOpen: (() -> Unit)? = null,
    ) {
        val viewModel = harness.viewModel()
        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            DdiaryTheme(darkTheme = false) {
                targetRangeSection(
                    state = state,
                    actions = actions(viewModel, displayUnit, onOpen),
                    displayUnit = displayUnit,
                )
            }
        }
        composeRule.waitForIdle()
    }

    /**
     * Renders the dialog content in the test's own window: the `Dialog` window used in the app is not
     * part of these assertions (the row test covers the open action), so no extra window to idle.
     */
    private fun showDialog(
        harness: TargetRangeHarness = TargetRangeHarness(),
        displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    ) {
        val viewModel = harness.viewModel()
        viewModel.onOpen(displayUnit)
        composeRule.setContent {
            val state by viewModel.state.collectAsState()
            DdiaryTheme(darkTheme = false) {
                state.dialog?.let { dialog ->
                    targetRangeDialogContent(
                        dialog = dialog,
                        actions = actions(viewModel, displayUnit),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun actions(
        viewModel: TargetRangeViewModel,
        displayUnit: DisplayUnit,
        onOpen: (() -> Unit)? = null,
    ) = TargetRangeActions(
        onOpen = { onOpen?.invoke() ?: viewModel.onOpen(displayUnit) },
        onLowChanged = viewModel::onLowChanged,
        onHighChanged = viewModel::onHighChanged,
        onReset = viewModel::onReset,
        onCancel = viewModel::onCancel,
        onSave = viewModel::onSaveClicked,
    )
}
