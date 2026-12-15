package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSite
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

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

    @Test
    fun aStorageFailureKeepsTheFormAndIsLoggedOnceByTheService() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.saveFailure = IllegalStateException("disk full")
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository), logger = logger)
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSiteSelected(InjectionSite.ARM)
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.insulin.saveErrorVisible)
        assertEquals("4", state.insulin.doseText)
        assertEquals(InjectionSite.ARM, state.insulin.site)
        assertFalse(state.insulin.isSaving)
        assertEquals("diary.insulin_write_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsARedactedError() = runInsulinFormTest {
        val idGenerator = FakeIdGenerator(failureOnCall = 2, failureMessage = "4 U at 13:20")
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(idGenerator = idGenerator, logger = logger)
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.insulin.saveErrorVisible)
        val record = logger.records.single()
        assertEquals("ui.insulin_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        assertFalse(assertNotNull(record.error).stackTrace.contains("4 U"))
    }

    @Test
    fun aDoubleTapWhileSavingWritesOneRecord() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.insulin.isSaving)
        viewModel.insulinForm.onSaveClicked()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.saved.size)
    }

    private fun localTime(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(LocalDateTime.of(2026, 12, 14, hour, minute))
}
