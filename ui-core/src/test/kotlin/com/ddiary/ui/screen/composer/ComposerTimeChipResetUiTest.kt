package com.ddiary.ui.screen.composer

import java.util.Locale
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.LocalTime
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.screen.manualglucose.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// T10.86 (UI spec 0013 section 2): the reset icon in the time chip and offset buttons that do not move.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerTimeChipResetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))

    private fun show(): ComposerViewModel =
        composeRule.showComposerSheet(createComposerViewModel(clock = clock).apply { onOpened() })

    private fun offsetsPosition(): Offset =
        composeRule.onNodeWithTag(TIME_OFFSETS_TAG).fetchSemanticsNode().positionInRoot

    private fun shiftEarlier() {
        composeRule.onNodeWithContentDescription("10 minutes earlier").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun theOffsetButtonsKeepTheirPositionWhenTheTimeChanges() {
        show()
        val before = offsetsPosition()

        shiftEarlier()

        assertEquals(before, offsetsPosition())
        composeRule.onNodeWithText(time(12, 20)).assertIsDisplayed()
    }

    @Test
    fun theResetIconSetsTheTimeToNowAndIsItsOwnTouchTarget() {
        val vm = show()
        composeRule.onAllNodesWithContentDescription("Set the time to now").assertCountEquals(0)
        shiftEarlier()

        val reset = composeRule.onNodeWithContentDescription("Set the time to now")
        reset.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        reset.performClick()
        composeRule.waitForIdle()

        assertFalse(vm.state.value.time.changed)
        assertFalse(vm.state.value.time.datePickerVisible)
        composeRule.onNodeWithText("Now").assertIsDisplayed()
    }

    @Test
    fun aTapOnTheRestOfTheChangedChipOpensThePickers() {
        val vm = show()
        shiftEarlier()

        composeRule.onNodeWithText(time(12, 20)).performClick()
        composeRule.waitForIdle()

        assertTrue(vm.state.value.time.datePickerVisible)
    }

    @Test
    fun anotherDayShowsAShortDateWithoutTheYear() {
        clock.epochMs = epochMs(2026, 12, 14, 0, 5)
        show()

        shiftEarlier()

        composeRule.onNodeWithText("Dec 13, ${time(23, 55)}").assertIsDisplayed()
    }

    private fun time(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.US).format(LocalTime.of(hour, minute))
}
