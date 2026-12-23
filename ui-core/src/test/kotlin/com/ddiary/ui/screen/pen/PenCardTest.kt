package com.ddiary.ui.screen.pen

import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import com.ddiary.domain.insulin.PenScan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Closing and window behaviour of the pop-up card (UI spec 0009 section 2, "Closing the card"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val harness = PenSheetHarness(pens = listOf(rememberedPen()))
    private val scan = penScan(penReading(minutesAgo = 20, units = 1.0), penReading(minutesAgo = 19, units = 6.0))

    private fun show(accessibility: AccessibilityManager? = null) {
        composeRule.setContent {
            val manager = accessibility ?: LocalAccessibilityManager.current
            CompositionLocalProvider(LocalAccessibilityManager provides manager) { penSheet(harness.controller) }
        }
        composeRule.mainClock.autoAdvance = false
    }

    private fun send(event: PenReadEvent) {
        composeRule.runOnUiThread { harness.controller.onReadEvent(event) }
        settle()
    }

    private fun read(readId: Long, read: PenScan = scan) {
        send(PenReadEvent.Started(readId))
        send(PenReadEvent.Finished(readId, read))
    }

    private fun settle() = pass(SETTLE_MS)

    private fun pass(millis: Long) {
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.waitForIdle()
    }

    private fun assertOpen() = assert(harness.controller.state.value != PenSheetUiState.Hidden) { "card closed" }

    private fun assertClosed() = assertEquals(PenSheetUiState.Hidden, harness.controller.state.value)

    private fun airShotPart() = composeRule.onNodeWithContentDescription("Air shot, 6 U at", substring = true)

    private fun card() = composeRule.onNodeWithText("Saved to the diary")

    private fun dialog() = ShadowDialog.getLatestDialog() as ComponentDialog

    private fun back() {
        composeRule.runOnUiThread { dialog().onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    @Test
    fun theResultClosesByItselfAfterEightSeconds() {
        show()
        read(1)

        pass(7_000)
        assertOpen()
        pass(1_500)
        assertClosed()
        card().assertDoesNotExist()
    }

    @Test
    fun nothingNewClosesByItselfToo() {
        harness.insulin.seed(listOf(harness.manualDose(minutesAgo = 20, units = 4.0)))
        show()
        read(1, penScan(penReading(minutesAgo = 20, units = 4.0)))

        composeRule.onNodeWithText("No new doses").assertIsDisplayed()
        pass(8_500)
        assertClosed()
    }

    @Test
    fun theTimeDoesNotRunUnderAFingerAndStartsAgainAfterTheTouch() {
        show()
        read(1)
        pass(5_000)

        card().performTouchInput { down(center) }
        settle()
        pass(20_000)
        assertOpen()

        card().performTouchInput { up() }
        settle()
        pass(7_000)
        assertOpen()
        pass(1_500)
        assertClosed()
    }

    @Test
    fun theTimeDoesNotRunWhileAChangeIsWritten() {
        val gate = CompletableDeferred<Unit>()
        harness.insulin.updateGate = gate
        show()
        read(1)

        airShotPart().performClick()
        settle()
        pass(20_000)
        assertOpen()

        composeRule.runOnUiThread { gate.complete(Unit) }
        settle()
        pass(8_500)
        assertClosed()
    }

    @Test
    fun aFailedWriteShowsItsMessageAndKeepsTheCard() {
        show()
        read(1)
        harness.insulin.base.saveFailure = IllegalStateException("disk")

        airShotPart().performClick()
        settle()

        composeRule.onNodeWithText("Couldn't save the change — try again").assertIsDisplayed()
        airShotPart().assertIsNotSelected()
        pass(60_000)
        assertOpen()
    }

    @Test
    fun anErrorStaysUntilTheUserClosesIt() {
        show()
        send(PenReadEvent.Started(1))
        send(PenReadEvent.Failed(1, PenReadFailure.TAG_LOST))

        pass(60_000)
        composeRule.onNodeWithText("The pen was moved away too early").assertIsDisplayed()
        back()
        assertClosed()
    }

    @Test
    fun theLongerAccessibilityTimeIsRespected() {
        show(
            object : AccessibilityManager {
                override fun calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis: Long,
                    containsIcons: Boolean,
                    containsText: Boolean,
                    containsControls: Boolean,
                ): Long = 30_000
            },
        )
        read(1)

        pass(29_000)
        assertOpen()
        pass(1_500)
        assertClosed()
    }

    @Test
    fun aSwipeDownClosesTheCard() {
        show()
        read(1)

        card().performTouchInput { swipeDown(startY = centerY, endY = centerY + 600f) }
        settle()

        assertClosed()
    }

    @Test
    fun aShortQuickSwipeClosesTheCardAndASlowOneDoesNot() {
        show()
        read(1)
        val short = with(composeRule.density) { 40.dp.toPx() }

        card().performTouchInput { swipeDown(startY = centerY, endY = centerY + short, durationMillis = 2_000) }
        settle()
        assertOpen()

        card().performTouchInput { swipeDown(startY = centerY, endY = centerY + short, durationMillis = 80) }
        settle()
        assertClosed()
    }

    @Test
    fun neitherASwipeNorBackClosesTheCardWhileReading() {
        show()
        send(PenReadEvent.Started(1))

        composeRule.onNodeWithText("Reading the pen…").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 600f)
        }
        back()
        pass(60_000)

        assertEquals(PenSheetUiState.Reading, harness.controller.state.value)
    }

    @Test
    fun backClosesTheResult() {
        show()
        read(1)

        back()

        assertClosed()
    }

    @Test
    fun theCardOffersACloseAccessibilityAction() {
        show()
        read(1)

        val actions = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        composeRule.runOnUiThread { actions.single { it.label == "Close" }.action() }
        settle()

        assertClosed()
    }

    @Test
    fun theWindowSitsAtTheBottomWithoutScrimAndLetsTouchesThrough() {
        show()
        read(1)

        val attributes = dialog().window!!.attributes
        assertEquals(Gravity.BOTTOM, attributes.gravity and Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(WindowManager.LayoutParams.WRAP_CONTENT, attributes.height)
        assertEquals(0, attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        assert(attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0)
    }

    @Test
    fun aNewReadReplacesTheCardAndTheOldTimerDoesNotCloseIt() {
        show()
        read(1)
        val first = dialog()
        pass(6_000)

        read(2, penScan(penReading(minutesAgo = 2, units = 3.0)))

        assert(dialog() !== first) { "a new read raises a new window above what was opened since" }
        pass(6_000)
        assertOpen()
        composeRule.onNodeWithText("3 U").assertIsDisplayed()
        pass(2_500)
        assertClosed()
    }

    private companion object {
        const val SETTLE_MS = 100L
    }
}
