package com.ddiary.ui.screen.pen

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.ddiary.domain.insulin.PenScan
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

    private fun PenSheetHarness.showResult(vararg read: PenScan = arrayOf(scan)) {
        show(this)
        send(PenReadEvent.Started(1))
        send(PenReadEvent.Finished(1, read.single()))
    }

    private fun top(text: String): Float = composeRule.onNodeWithText(text, substring = true)
        .fetchSemanticsNode().positionInWindow.y

    @Test
    fun readingShowsItsTextAndOffersNoButton() {
        val harness = PenSheetHarness()
        show(harness)
        harness.send(PenReadEvent.Started(1))

        composeRule.onNodeWithText("Reading the pen…").assertIsDisplayed()
        composeRule.onNodeWithText("Hold the pen to the back of the phone until the result appears").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Reading the pen…").assertExists()
        composeRule.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    fun newPenShowsChipsAndSaveLeadsToTheCard() {
        val harness = PenSheetHarness()
        harness.showResult()

        composeRule.onNodeWithText("New pen").assertIsDisplayed()
        composeRule.onNodeWithText("NovoPen 6 · No. …3456 · 2 doses in memory").assertIsDisplayed()
        composeRule.onNodeWithText("Which insulin is in this pen?").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed()
        composeRule.onNodeWithText("Lantus").assertIsDisplayed()
        composeRule.onNodeWithText("Import doses").assertIsDisplayed()
        composeRule.onNodeWithText("last 7 days").assertIsDisplayed()
        composeRule.onNodeWithText("all in memory").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsEnabled()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Saved to the diary").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp · site: Not set").assertIsDisplayed()
        composeRule.onNodeWithText("Remove from the diary").assertIsDisplayed()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun realDosesComeFirstNewestFirstAndAnAirShotIsNamedInText() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult(
            penScan(
                penReading(minutesAgo = 90, units = 5.0),
                penReading(minutesAgo = 20, units = 1.0),
                penReading(minutesAgo = 19, units = 6.0),
            ),
        )

        composeRule.onNodeWithText("6 U").assertIsDisplayed()
        composeRule.onNodeWithText("5 U").assertIsDisplayed()
        composeRule.onNodeWithText("1 U").assertIsDisplayed()
        assertTrue(top("6 U") < top("5 U"))
        assertTrue(top("5 U") < top("1 U"))
        composeRule.onNodeWithText("air shot, not counted in calculations", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Â", substring = true).assertDoesNotExist()
    }

    @Test
    fun eachRowButtonNamesTheChangeAndWritesIt() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val doseTime = assertNotNullRow(harness, airShot = false)
        val airTime = assertNotNullRow(harness, airShot = true)

        composeRule.onNodeWithContentDescription("It's an air shot, 6 U at $doseTime").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("It's a dose, 1 U at $airTime").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("It's a dose").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("It's an air shot, 6 U at $doseTime").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("It's a dose").assertIsDisplayed()
        assertEquals(2, harness.insulin.base.updated.size)
    }

    private fun assertNotNullRow(harness: PenSheetHarness, airShot: Boolean): String =
        (harness.controller.state.value as PenSheetUiState.Result).doses.single { it.isAirShot == airShot }.timeText

    @Test
    fun removeFromTheDiaryDeletesTheNewDosesAndClosesTheCard() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()

        composeRule.onNodeWithText("Remove from the diary").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Saved to the diary").assertDoesNotExist()
        assertEquals(2, harness.insulin.base.softDeleted.size)
        assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
    }

    @Test
    fun nothingNewShowsOnlyItsTitleAndText() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 20, units = 4.0)))
        harness.showResult(penScan(penReading(minutesAgo = 20, units = 4.0)))

        composeRule.onNodeWithText("No new doses").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp · everything on the pen is already in the diary").assertIsDisplayed()
        composeRule.onNodeWithText("Saved to the diary").assertDoesNotExist()
        composeRule.onNodeWithText("Remove from the diary").assertDoesNotExist()
        composeRule.onNodeWithText("already in the diary (entered manually)").assertDoesNotExist()
    }

    @Test
    fun skippedDosesAreListedUnderTheNewOnesWithoutAButton() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 90, units = 4.0)))
        harness.showResult(penScan(penReading(minutesAgo = 90, units = 4.0), penReading(minutesAgo = 20, units = 6.0)))

        composeRule.onNodeWithText("already in the diary (entered manually)").assertIsDisplayed()
        composeRule.onNodeWithText("It's an air shot").assertIsDisplayed()
    }

    @Test
    fun eachErrorShowsItsText() {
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
        }
    }
}
