package com.ddiary.ui.screen.pen

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.ddiary.domain.insulin.PenScan
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
        composeRule.onNodeWithText("Fiasp · site: not set").assertIsDisplayed()
        composeRule.onNodeWithText("Done").assertIsDisplayed()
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
        composeRule.onNodeWithText("not counted", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Â", substring = true).assertDoesNotExist()
    }

    private fun part(kind: String, amount: String, time: String) =
        composeRule.onNodeWithContentDescription("$kind, $amount at $time")

    private fun timeOfRow(harness: PenSheetHarness, airShot: Boolean): String =
        (harness.controller.state.value as PenSheetUiState.Result).doses.single { it.isAirShot == airShot }.timeText

    @Test
    fun eachRowShowsItsKindAsSelectedAndReadsItWithDoseAndTime() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val doseTime = timeOfRow(harness, airShot = false)
        val airTime = timeOfRow(harness, airShot = true)

        part("Dose", "6 U", doseTime).assertIsSelected()
        part("Air shot", "6 U", doseTime).assertIsNotSelected()
        part("Dose", "1 U", airTime).assertIsNotSelected()
        part("Air shot", "1 U", airTime).assertIsSelected()
        listOf("Dose", "Air shot").forEach { kind ->
            part(kind, "6 U", doseTime).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
    }

    @Test
    fun aTapOnTheOtherPartWritesItAndTheRowFollows() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val airTime = timeOfRow(harness, airShot = true)

        part("Dose", "1 U", airTime).performClick()
        composeRule.waitForIdle()

        part("Dose", "1 U", airTime).assertIsSelected()
        part("Air shot", "1 U", airTime).assertIsNotSelected()
        composeRule.onNodeWithText("not counted", substring = true).assertDoesNotExist()
        assertEquals(listOf(false), harness.insulin.base.updated.map { it.isAirShot })
    }

    @Test
    fun theRowsKeepTheirPlacesSoASecondTapSwitchesTheSameDoseBack() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult(
            penScan(
                penReading(minutesAgo = 90, units = 5.0),
                penReading(minutesAgo = 20, units = 1.0),
                penReading(minutesAgo = 19, units = 6.0),
            ),
        )
        val amounts = listOf("6 U", "5 U", "1 U")
        // An air shot's amount is smaller, so the middle of the text marks the row.
        val places = { amounts.map { composeRule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.center.y } }
        val before = places()
        // The first two switch parts are those of the first row.
        val (dosePlace, airShotPlace) = switchParts().take(2).map { it.boundsInRoot.center }

        tapAt(airShotPlace)
        assertEquals(before, places())

        tapAt(dosePlace)
        assertEquals(before, places())
        val updated = harness.insulin.base.updated
        assertEquals(listOf(true, false), updated.map { it.isAirShot })
        assertEquals(1, updated.map { it.id }.distinct().size)
    }

    private fun switchParts() = composeRule.onAllNodes(isSelectable()).fetchSemanticsNodes()

    /** A tap on a place of the card, whatever is there now. */
    private fun tapAt(place: Offset) {
        val card = composeRule.onNode(isDialog())
        val origin = card.fetchSemanticsNode().boundsInRoot.topLeft
        card.performTouchInput { click(place - origin) }
        composeRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h891dp")
    fun inEnglishAChangeOfKindMovesNothing() = assertAChangeOfKindMovesNothing()

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h891dp")
    fun inRussianAChangeOfKindMovesNothing() = assertAChangeOfKindMovesNothing()

    /** The switch stays beside the dose and in its place, and the row keeps its height (the next row does not move). */
    private fun assertAChangeOfKindMovesNothing() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val places = { switchParts().map { it.boundsInRoot } }
        val before = places()
        // Beside the dose, not under it.
        val amount = composeRule.onNodeWithText("6 ", substring = true)
            .fetchSemanticsNode().boundsInRoot
        val first = before[0]
        assertTrue(first.left >= amount.right && first.top < amount.bottom, "switch $first, amount $amount")

        composeRule.onAllNodes(isSelectable())[1].performClick()
        composeRule.waitForIdle()
        assertEquals(before, places(), "the first dose as an air shot")

        composeRule.onAllNodes(isSelectable())[2].performClick()
        composeRule.waitForIdle()
        assertEquals(before, places(), "the air shot as a dose")
        assertEquals(listOf(true, false), harness.insulin.base.updated.map { it.isAirShot })
    }

    @Test
    fun aTapOnTheSelectedPartWritesNothing() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val doseTime = timeOfRow(harness, airShot = false)
        val airTime = timeOfRow(harness, airShot = true)

        part("Dose", "6 U", doseTime).performClick()
        part("Air shot", "1 U", airTime).performClick()
        composeRule.waitForIdle()

        assertTrue(harness.insulin.base.updated.isEmpty())
        part("Dose", "6 U", doseTime).assertIsSelected()
        part("Air shot", "1 U", airTime).assertIsSelected()
    }

    @Test
    fun aRunningWriteLocksTheSwitchesAndDoneAndAFailedOneLeavesTheRow() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        val gate = CompletableDeferred<Unit>()
        harness.insulin.updateGate = gate
        harness.showResult()
        val doseTime = timeOfRow(harness, airShot = false)
        harness.insulin.base.saveFailure = IllegalStateException("disk")

        part("Air shot", "6 U", doseTime).performClick()
        composeRule.waitForIdle()
        part("Air shot", "6 U", doseTime).assertIsNotEnabled()
        part("Dose", "6 U", doseTime).assertIsNotEnabled()
        composeRule.onNodeWithText("Done").assertIsNotEnabled()

        composeRule.runOnIdle { gate.complete(Unit) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Couldn't save the change — try again").assertIsDisplayed()
        composeRule.onNodeWithText("Could not read the pen", substring = true).assertDoesNotExist()
        part("Dose", "6 U", doseTime).assertIsSelected().assertIsEnabled()
        composeRule.onNodeWithText("Done").assertIsEnabled()
    }

    @Test
    fun doneClosesTheCardAndChangesNoRecord() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()

        composeRule.onNodeWithText("Done").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Saved to the diary").assertDoesNotExist()
        assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)
        assertTrue(harness.insulin.base.updated.isEmpty())
        assertTrue(harness.insulin.base.softDeleted.isEmpty())
    }

    @Test
    fun theCardOffersNoWayToDelete() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()

        // Two switch parts for each of the two doses, and Done.
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(5)
        composeRule.onNodeWithText("Remove from the diary").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h891dp")
    fun atALargeFontTheSwitchGoesUnderTheDose() {
        RuntimeEnvironment.setFontScale(2f)
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.showResult()
        val doseTime = timeOfRow(harness, airShot = false)

        val time = composeRule.onNodeWithText(doseTime, substring = true)
            .fetchSemanticsNode().boundsInWindow
        val switchPart = part("Dose", "6 U", doseTime).fetchSemanticsNode().boundsInWindow
        assertTrue(switchPart.top >= time.bottom, "switch $switchPart, time $time")
    }

    @Test
    fun nothingNewShowsOnlyItsTitleAndText() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 20, units = 4.0)))
        harness.showResult(penScan(penReading(minutesAgo = 20, units = 4.0)))

        composeRule.onNodeWithText("No new doses").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp · everything on the pen is already in the diary").assertIsDisplayed()
        composeRule.onNodeWithText("Saved to the diary").assertDoesNotExist()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
        composeRule.onNodeWithText("already in the diary (entered manually)").assertDoesNotExist()
    }

    @Test
    fun skippedDosesAreListedUnderTheNewOnesWithoutAButton() {
        val harness = PenSheetHarness(pens = listOf(rememberedPen()))
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 90, units = 4.0)))
        harness.showResult(penScan(penReading(minutesAgo = 90, units = 4.0), penReading(minutesAgo = 20, units = 6.0)))

        composeRule.onNodeWithText("already in the diary (entered manually)").assertIsDisplayed()
        // Only the new dose has a switch.
        composeRule.onNodeWithText("Dose").assertIsDisplayed()
        composeRule.onNodeWithText("Air shot").assertIsDisplayed()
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
