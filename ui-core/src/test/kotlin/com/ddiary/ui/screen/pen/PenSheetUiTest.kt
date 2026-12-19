package com.ddiary.ui.screen.pen

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class PenSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val scan = penScan(penReading(minutesAgo = 20, units = 1.0), penReading(minutesAgo = 19, units = 6.0))

    private fun show(harness: PenSheetHarness) {
        composeRule.setContent { penSheet(harness.controller) }
    }

    private fun PenSheetHarness.send(event: PenReadEvent) {
        composeRule.runOnIdle { controller.onReadEvent(event) }
        composeRule.waitForIdle()
    }

    @Test
    fun readingShowsItsTextAndOffersNoButton() {
        val harness = PenSheetHarness()
        show(harness)
        harness.send(PenReadEvent.Started(1))

        composeRule.onNodeWithText("Reading the pen…").assertIsDisplayed()
        composeRule.onNodeWithText("Hold the pen to the back of the phone until the result appears").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Reading the pen…").assertExists()
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun newPenShowsChipsAndSaveLeadsToTheResult() {
        val harness = PenSheetHarness()
        show(harness)
        harness.send(PenReadEvent.Started(1))
        harness.send(PenReadEvent.Finished(1, scan))

        composeRule.onNodeWithText("New pen").assertIsDisplayed()
        composeRule.onNodeWithText("NovoPen 6 · No. …3456 · 2 doses in memory").assertIsDisplayed()
        composeRule.onNodeWithText("Which insulin is in this pen?").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
        composeRule.onNodeWithText("Lantus").assertIsDisplayed()
        composeRule.onNodeWithText("Import doses").assertIsDisplayed()
        composeRule.onNodeWithText("last 7 days").assertIsDisplayed()
        composeRule.onNodeWithText("all in memory").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsEnabled()
        composeRule.onNodeWithText("Save").assertIsEnabled()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Fiasp pen read").assertIsDisplayed()
        composeRule.onNodeWithText("New doses: 2 · already in the diary: 0 · site: Not set").assertIsDisplayed()
        composeRule.onNodeWithText("air shot · not counted in calculations").assertIsDisplayed()
        composeRule.onNodeWithText("Change time, site or delete in History").assertIsDisplayed()
        composeRule.onNodeWithText("Undo import").assertIsDisplayed()
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun theAirShotSwitchTogglesARowAndUndoClosesTheSheet() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        show(harness)
        harness.send(PenReadEvent.Started(1))
        harness.send(PenReadEvent.Finished(1, scan))

        composeRule.onNodeWithText("new").assertIsDisplayed()
        composeRule.onAllNodes(isToggleable())[1].performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(isToggleable())[1].assertIsOn()

        composeRule.onNodeWithText("Undo import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
        assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
    }

    @Test
    fun nothingNewShowsTheNoNewDosesLineWithoutSwitchesOrUndo() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 20, units = 4.0)))
        show(harness)
        harness.send(PenReadEvent.Started(1))
        harness.send(PenReadEvent.Finished(1, penScan(penReading(minutesAgo = 20, units = 4.0))))

        composeRule.onNodeWithText("No new doses").assertIsDisplayed()
        composeRule.onNodeWithText("New doses: 0 · already in the diary: 1 · site: Not set").assertIsDisplayed()
        composeRule.onNodeWithText("already in the diary (entered manually)").assertIsDisplayed()
        composeRule.onNodeWithText("Undo import").assertDoesNotExist()
        composeRule.onAllNodes(isToggleable()).assertCountEquals(0)
        composeRule.onNodeWithText("Done").assertIsEnabled()
    }

    @Test
    fun eachErrorShowsItsTextAndGotItClosesTheSheet() {
        val cases = listOf(
            PenReadFailure.TAG_LOST to "The pen was moved away too early",
            PenReadFailure.NOT_A_PEN to "This NFC tag is not a supported pen",
            PenReadFailure.UNSUPPORTED to "This pen model or firmware is not supported yet",
            PenReadFailure.MALFORMED to "Could not read the pen — try again",
        )
        val harness = PenSheetHarness()
        show(harness)
        cases.forEachIndexed { index, (reason, title) ->
            val readId = index + 1L
            harness.send(PenReadEvent.Started(readId))
            harness.send(PenReadEvent.Failed(readId, reason))
            composeRule.onNodeWithText(title).assertIsDisplayed()
            if (reason == PenReadFailure.TAG_LOST) {
                composeRule.onNodeWithText(
                    "Hold it again until the result appears. Doses already read are not duplicated.",
                ).assertIsDisplayed()
            }
            composeRule.onNodeWithText("Got it").assertIsEnabled()
        }
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Got it").assertDoesNotExist()
    }
}
