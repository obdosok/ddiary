package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class InsulinFormDuplicateTest {
    @Test
    fun aPossibleDuplicateShowsTheExistingDoseAndCancelKeepsTheForm() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.duplicate = existingInsulinRecord(FakeClock(0L))
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(repository = repository),
            idGenerator = idGenerator,
        )
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val prompt = assertNotNull(viewModel.state.value.insulin.pendingDuplicate)
        assertEquals(InsulinCategory.BOLUS, prompt.category)
        assertEquals("4", prompt.doseText)
        assertEquals(localTime(13, 20), prompt.timeText)
        assertFalse(prompt.fromNfcPen)
        assertTrue(repository.saved.isEmpty())
        assertEquals(1, idGenerator.issued.size)

        viewModel.insulinForm.onDuplicateAnswered(confirmed = false)
        assertNull(viewModel.state.value.insulin.pendingDuplicate)
        assertEquals("4", viewModel.state.value.insulin.doseText)
        assertTrue(viewModel.state.value.isOpen)

        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(2, idGenerator.issued.size, "a second Save is a new action")
        assertNotNull(viewModel.state.value.insulin.pendingDuplicate)
    }

    @Test
    fun anNfcDuplicateUsesTheNfcWording() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.duplicate = existingInsulinRecord(FakeClock(0L), source = SourceId.NFC_PEN)
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(assertNotNull(viewModel.state.value.insulin.pendingDuplicate).fromNfcPen)
    }

    @Test
    fun confirmingReusesTheSaveTraceReference() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.duplicate = existingInsulinRecord(FakeClock(0L))
        val idGenerator = FakeIdGenerator()
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(repository = repository),
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        val traceId = idGenerator.issued.single()

        repository.saveFailure = IllegalStateException("disk full")
        viewModel.insulinForm.onDuplicateAnswered(confirmed = true)
        advanceUntilIdle()

        assertNull(viewModel.state.value.insulin.pendingDuplicate)
        assertTrue(viewModel.state.value.insulin.saveErrorVisible)
        assertEquals(2, idGenerator.issued.size, "confirming must not create a second trace reference")
        assertEquals(traceId, logger.records.single().traceId.value)
        assertTrue(repository.saved.isEmpty())
    }

    private fun localTime(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(LocalDateTime.of(2026, 12, 14, hour, minute))
}
