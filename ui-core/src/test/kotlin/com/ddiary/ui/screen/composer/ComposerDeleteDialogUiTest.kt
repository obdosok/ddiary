package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerDeleteDialogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theDeleteDialogNamesTheInsulinRecordTimeAndNfcSource() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeInsulinRepository()
        val record = existingInsulinRecord(clock, source = SourceId.NFC_PEN)
        repository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(
            clock = clock,
            insulin = InsulinFakes(repository = repository),
        )
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithContentDescription("Delete").performClick()

        composeRule.onNodeWithText("Delete record?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Bolus 4 U · ${localTime(13, 20)}. It disappears from History and the chart.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            "It came from the NFC pen and won't come back on the next read.",
        ).assertIsDisplayed()
        val dialogCancel = composeRule.onNode(
            hasText("Cancel") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
        )
        val dialogDelete = composeRule.onNode(
            hasText("Delete") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
        )
        composeRule.waitForIdle()
        dialogCancel.assertIsDisplayed()
        dialogDelete.assertIsDisplayed()
        assertTouchTarget(dialogCancel)
        assertTouchTarget(dialogDelete)
        assertTrue(repository.softDeleted.isEmpty())
    }

    @Test
    fun theDeleteDialogNamesAGlucoseRecordWithoutASourceNote() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeGlucoseRepository()
        val record = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 0),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0,
        )
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithContentDescription("Delete").performClick()

        composeRule.onNodeWithText(
            "124\u00A0mg/dL · ${localTime(10, 30)}. It disappears from History and the chart.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("It came from the NFC pen", substring = true).assertDoesNotExist()
    }

    @Test
    fun editorDeleteButtonAndDialogActionsHaveTouchTargetsAndCancelChangesNothing() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeGlucoseRepository()
        val record = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 13, 50), utcOffsetSeconds = 0),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0,
        )
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)

        assertTouchTarget(composeRule.onNodeWithContentDescription("Delete"))
        composeRule.onNodeWithContentDescription("Delete").performClick()
        val dialogCancel = composeRule.onNode(
            hasText("Cancel") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
        )
        dialogCancel.performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Delete record?").assertDoesNotExist()
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(repository.softDeleted.isEmpty())
        assertFalse(viewModel.state.value.deleteErrorVisible)
    }

    @Test
    fun whileDeleteIsInFlightSaveIsDisabledAndTheSheetStaysOpen() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeGlucoseRepository()
        val record = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 13, 50), utcOffsetSeconds = 0),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0,
        )
        repository.emit(listOf(record))
        val gate = CompletableDeferred<Unit>()
        repository.softDeleteGate = gate
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        composeRule.showComposerSheet(viewModel)

        try {
            composeRule.onNodeWithContentDescription("Delete").performClick()
            val dialogDelete = composeRule.onNode(
                hasText("Delete") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
            )
            dialogDelete.performClick()
            composeRule.waitUntil(5_000) { viewModel.state.value.isDeleting }
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Save").assertIsNotEnabled()
            composeRule.onNodeWithContentDescription("Cancel").performClick()
            composeRule.waitForIdle()
            assertTrue(viewModel.state.value.isOpen)
            assertTrue(viewModel.state.value.isDeleting)
        } finally {
            gate.complete(Unit)
        }
        composeRule.waitUntil(5_000) { !viewModel.state.value.isOpen }
    }

    private fun assertTouchTarget(node: SemanticsNodeInteraction) {
        node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    private fun localTime(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(LocalDateTime.of(2026, 12, 14, hour, minute))
}
