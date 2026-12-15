package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerDeleteTest {
    @Test
    fun deleteFromTheEditorOpensTheDialogAndCancelChangesNothing() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()

        val prompt = assertIs<DeleteRecordPrompt.Glucose>(viewModel.state.value.deletePrompt)
        assertEquals("124\u00A0mg/dL", prompt.valueText)
        assertEquals("10:30\u202FAM", prompt.timeText)
        assertEquals(SourceId.MANUAL, prompt.source)
        assertTrue(viewModel.state.value.isOpen)

        viewModel.recordActions.onDeleteDismissed()

        assertNull(viewModel.state.value.deletePrompt)
        assertTrue(viewModel.state.value.isOpen)
        assertEquals("g1", viewModel.state.value.editingRecordId)
        assertTrue(repository.softDeleted.isEmpty())
        assertNotNull(repository.findActiveById(record.id))
    }

    @Test
    fun confirmingDeleteSoftDeletesClosesTheEditorAndEmitsDeleted() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository)
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(record.id), repository.softDeleted)
        assertNull(repository.findActiveById(record.id))
        assertFalse(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.deletePrompt)
        assertFalse(viewModel.state.value.deleteErrorVisible)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Deleted), effects)
    }

    @Test
    fun undoAfterDeleteRestoresTheRecordOnce() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()
        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(record.id), repository.restored)
        assertNotNull(repository.findActiveById(record.id))
    }

    @Test
    fun aFailedDeleteKeepsTheEditorShowsTheErrorAndIsLoggedOnceWithATrace() = runComposerTest {
        val repository = FakeGlucoseRepository()
        repository.saveFailure = IllegalStateException("124 mg/dL")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val reading = glucoseRecord()
        repository.emit(listOf(reading))
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onEditOpened(reading.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.deleteErrorVisible)
        assertNull(state.deletePrompt)
        assertEquals("g1", state.editingRecordId)
        assertNotNull(repository.findActiveById(reading.id))
        val record = logger.records.single()
        assertEquals("diary.record_delete_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        assertFalse(assertNotNull(record.error).stackTrace.contains("124"))
    }

    @Test
    fun deletingARecordThatIsAlreadyGoneClosesTheEditorWithoutAnError() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository, logger = logger)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        repository.emit(emptyList())

        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isOpen)
        assertFalse(state.deleteErrorVisible)
        assertNull(state.deletePrompt)
        assertTrue(repository.softDeleted.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun theInsulinPromptCarriesTheCategoryDoseTimeAndSource() = runComposerTest {
        val repository = FakeInsulinRepository()
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val record = existingInsulinRecord(clock, source = SourceId.NFC_PEN)
        repository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(
            clock = clock,
            insulin = InsulinFakes(repository = repository),
            idGenerator = FakeIdGenerator(),
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()

        val prompt = assertIs<DeleteRecordPrompt.Insulin>(viewModel.state.value.deletePrompt)
        assertEquals("4", prompt.doseText)
        assertEquals("1:20\u202FPM", prompt.timeText)
        assertEquals(SourceId.NFC_PEN, prompt.source)
    }

    @Test
    fun aDeleteInFlightBlocksDismissalReopenAndSaveThenCloses() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val gate = CompletableDeferred<Unit>()
        repository.softDeleteGate = gate
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()

        assertTrue(viewModel.state.value.isDeleting)
        assertTrue(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.deletePrompt)
        assertTrue(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
        viewModel.recordActions.onDeleteRequested()
        assertNull(viewModel.state.value.deletePrompt)
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        runCurrent()
        assertTrue(repository.updated.isEmpty())
        assertFalse(viewModel.state.value.glucose.isSaving)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isDeleting)
        assertFalse(viewModel.state.value.isOpen)
        assertEquals(listOf(record.id), repository.softDeleted)
    }

    @Test
    fun aLateDeleteSuccessDoesNotCloseTheRecordNowInTheEditor() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val first = glucoseRecord()
        val second = glucoseRecord(id = "g2")
        repository.emit(listOf(first, second))
        val gate = CompletableDeferred<Unit>()
        repository.softDeleteGate = gate
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(first.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()
        assertTrue(viewModel.state.value.isDeleting)

        viewModel.onEditOpened(second.id)
        advanceUntilIdle()
        assertEquals(second.id, viewModel.state.value.editingRecordId)
        assertFalse(viewModel.state.value.isDeleting)

        gate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(second.id, state.editingRecordId)
        assertFalse(state.isDeleting)
        assertFalse(state.deleteErrorVisible)
        assertEquals(listOf(first.id), repository.softDeleted)
    }

    @Test
    fun aLateDeleteFailureDoesNotMutateTheRecordNowInTheEditor() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val first = glucoseRecord()
        val second = glucoseRecord(id = "g2")
        repository.emit(listOf(first, second))
        val gate = CompletableDeferred<Unit>()
        repository.softDeleteGate = gate
        repository.saveFailure = IllegalStateException("124 mg/dL")
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(repository = repository, logger = logger)
        viewModel.onEditOpened(first.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()
        assertTrue(viewModel.state.value.isDeleting)

        viewModel.onEditOpened(second.id)
        advanceUntilIdle()
        assertEquals(second.id, viewModel.state.value.editingRecordId)

        gate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(second.id, state.editingRecordId)
        assertFalse(state.isDeleting)
        assertFalse(state.deleteErrorVisible)
        assertNotNull(repository.findActiveById(first.id))
        assertEquals("diary.record_delete_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun insulinDeleteAndRestoreUseTheInsulinRecordTypeThroughTheStateHolder() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val glucoseRepository = FakeGlucoseRepository()
        val insulinRepository = FakeInsulinRepository()
        val record = existingInsulinRecord(clock, source = SourceId.NFC_PEN)
        glucoseRepository.emit(listOf(glucoseRecord(id = "g1")))
        insulinRepository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(
            clock = clock,
            repository = glucoseRepository,
            insulin = InsulinFakes(repository = insulinRepository),
        )
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()

        viewModel.recordActions.onDeleteRequested()
        assertIs<DeleteRecordPrompt.Insulin>(viewModel.state.value.deletePrompt)
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.isDeleting)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Deleted), effects)
        assertEquals(listOf(record.id), insulinRepository.softDeleted)
        assertTrue(glucoseRepository.softDeleted.isEmpty())
        assertNull(insulinRepository.findActiveById(record.id))
        assertNotNull(glucoseRepository.findActiveById("g1"))

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(record.id), insulinRepository.restored)
        assertTrue(glucoseRepository.restored.isEmpty())
        assertNotNull(insulinRepository.findActiveById(record.id))
        assertNotNull(glucoseRepository.findActiveById("g1"))
    }

    private fun glucoseRecord(id: String = "g1"): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun runComposerTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            advanceUntilIdle()
            Dispatchers.resetMain()
        }
    }
}
