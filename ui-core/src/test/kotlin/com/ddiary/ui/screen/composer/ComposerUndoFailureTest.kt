package com.ddiary.ui.screen.composer

import androidx.lifecycle.viewModelScope
import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerUndoFailureTest {
    @Test
    fun aStorageFailureDuringRestoreIsLoggedOnceByTheUseCaseNotTheUi() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("diary.record_restore_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued[1], logged.traceId.value)
        assertFalse(assertNotNull(logged.error).stackTrace.contains("124"))
        assertTrue(repository.restored.isEmpty())
        assertNull(repository.findActiveById(record.id))
    }

    @Test
    fun anUnexpectedFailureDuringRestoreIsLoggedOnceAsUiRecordRestoreFailed() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")
        logger.failNextLogWith = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("ui.record_restore_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued[1], logged.traceId.value)
        val error = assertNotNull(logged.error)
        assertTrue(error.typeName.endsWith("IllegalStateException"))
        assertFalse(error.stackTrace.contains("124"))
        assertTrue(repository.restored.isEmpty())
    }

    @Test
    fun aStorageFailureDuringUndoSaveIsLoggedOnceByTheUseCaseNotTheUi() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("diary.record_undo_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued[1], logged.traceId.value)
        assertFalse(assertNotNull(logged.error).stackTrace.contains("124"))
        assertEquals(1, repository.updated.size)
        assertEquals(130.0, repository.updated.single().value.mgDl)
    }

    @Test
    fun anUnexpectedFailureDuringUndoSaveIsLoggedOnceAsUiRecordUndoFailed() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")
        logger.failNextLogWith = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("ui.record_undo_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued[1], logged.traceId.value)
        val error = assertNotNull(logged.error)
        assertTrue(error.typeName.endsWith("IllegalStateException"))
        assertFalse(error.stackTrace.contains("124"))
        assertEquals(1, repository.updated.size)
    }

    @Test
    fun aStorageFailureDuringUndoOfANewSaveIsLoggedOnceByTheUseCaseNotTheUi() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("diary.record_delete_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued.last(), logged.traceId.value)
        assertFalse(assertNotNull(logged.error).stackTrace.contains("124"))
        assertTrue(repository.softDeleted.isEmpty())
        assertNotNull(repository.findActiveById(repository.saved.single().id))
    }

    @Test
    fun anUnexpectedFailureDuringUndoOfANewSaveIsLoggedOnceAsUiRecordUndoFailed() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            repository = repository,
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        repository.saveFailure = IllegalStateException("124 mg/dL")
        logger.failNextLogWith = IllegalStateException("124 mg/dL")

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val logged = logger.records.single()
        assertEquals("ui.record_undo_failed", logged.eventCode.value)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(idGenerator.issued.last(), logged.traceId.value)
        val error = assertNotNull(logged.error)
        assertTrue(error.typeName.endsWith("IllegalStateException"))
        assertFalse(error.stackTrace.contains("124"))
        assertTrue(repository.softDeleted.isEmpty())
    }

    @Test
    fun cancellationDuringRestoreIsRethrownAndNotLogged() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository, logger = logger)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        repository.restoreGate = gate
        repository.saveFailure = CancellationException("cancelled")
        val scopeJob = viewModel.viewModelScope.coroutineContext[Job]!!
        val before = scopeJob.children.toSet()

        viewModel.recordActions.onUndo()
        runCurrent()
        val undoJob = scopeJob.children.single { it !in before }
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(undoJob.isCancelled)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.restored.isEmpty())
    }

    @Test
    fun cancellationDuringUndoSaveIsRethrownAndNotLogged() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val logger = FakeLogger()
        val record = glucoseRecord()
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository, logger = logger)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        repository.updateGate = gate
        repository.saveFailure = CancellationException("cancelled")
        val scopeJob = viewModel.viewModelScope.coroutineContext[Job]!!
        val before = scopeJob.children.toSet()

        viewModel.recordActions.onUndo()
        runCurrent()
        val undoJob = scopeJob.children.single { it !in before }
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(undoJob.isCancelled)
        assertTrue(logger.records.isEmpty())
        assertEquals(1, repository.updated.size)
    }

    private fun glucoseRecord(): GlucoseReading = GlucoseReading(
        id = "g1",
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
