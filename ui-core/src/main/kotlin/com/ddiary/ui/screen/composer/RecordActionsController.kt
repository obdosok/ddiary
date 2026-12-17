package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.RecordActionResult
import com.ddiary.diary.RecordType
import com.ddiary.domain.DomainError
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Record actions of the composer editor: the delete confirmation, its "Undo" restore, and the Save
 * "Undo" of a new record or an edit. One pending undo follows the latest action; a later save or
 * delete replaces it (docs/specs/ui/0004-history-and-edit.md; docs/specs/ui/0013-home-and-app-shell.md).
 */
internal class RecordActionsController(
    private val store: ComposerStateStore,
    private val dependencies: ComposerDependencies,
    private val time: ManualGlucoseDisplay,
    private val insulinFormatter: InsulinDoseFormatter,
    private val scope: CoroutineScope,
    private val effectChannel: Channel<ComposerUiEffect>,
) {
    private val idGenerator = dependencies.idGenerator
    private val logger = dependencies.logger
    private val clock = dependencies.clock
    private var editingRecord: HistoryRecord? = null
    private var pendingUndo: PendingUndo? = null
    private var deleteSequence = 0L
    private var activeDelete: Long? = null

    fun onEditorOpened(record: HistoryRecord?) {
        editingRecord = record
        activeDelete = null
    }

    fun onSaved(type: RecordType, id: String, edited: Boolean) {
        if (!edited) {
            pendingUndo = PendingUndo.SaveNew(type, id)
            return
        }
        val previous = editingRecord?.takeIf { it.id == id }
        pendingUndo = previous?.let(PendingUndo::SaveEdit)
    }

    fun onDeleteRequested() {
        val snapshot = store.current()
        val record = editingRecord ?: return
        if (snapshot.isDeleting || snapshot.anyFormSaving()) return
        val prompt = when (record) {
            is HistoryRecord.Glucose -> DeleteRecordPrompt.Glucose(
                valueText = time.formatter.format(record.reading.value, time.unit),
                timeText = insulinFormatter.formatTime(record.reading.eventTime),
                source = record.reading.source,
            )
            is HistoryRecord.Insulin -> DeleteRecordPrompt.Insulin(
                category = record.record.category,
                doseText = insulinFormatter.formatDose(record.record.dose),
                timeText = insulinFormatter.formatTime(record.record.eventTime),
                source = record.record.source,
            )
            is HistoryRecord.Meal -> null
        }
        if (prompt != null) {
            store.update { it.copy(deletePrompt = prompt, deleteErrorVisible = false) }
        }
    }

    fun onDeleteDismissed() {
        store.update { it.copy(deletePrompt = null) }
    }

    fun onDeleteConfirmed() {
        val snapshot = store.current()
        if (snapshot.isDeleting || snapshot.deletePrompt == null) return
        val record = editingRecord ?: return
        val type = record.type()
        val traceId = TraceId(idGenerator.nextId())
        val operation = ++deleteSequence
        activeDelete = operation
        store.update { it.copy(isDeleting = true, deletePrompt = null, deleteErrorVisible = false) }
        scope.launch {
            val outcome = runCatching { dependencies.deleteRecord(type, record.id, traceId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) {
                clearDeletingIfCurrent(operation, record.id)
                throw failure
            }
            finishDelete(operation, record, type, traceId, outcome)
        }
    }

    private suspend fun finishDelete(
        operation: Long,
        record: HistoryRecord,
        type: RecordType,
        traceId: TraceId,
        outcome: Result<RecordActionResult>,
    ) {
        val applies = isCurrentDelete(operation, record.id)
        if (applies) activeDelete = null
        val failure = outcome.exceptionOrNull()
        when {
            failure != null -> onDeleteFailure(failure, traceId, applies)
            outcome.getOrNull() == RecordActionResult.Done -> {
                pendingUndo = PendingUndo.Delete(type, record.id)
                if (applies) {
                    editingRecord = null
                    store.update { it.closed() }
                }
                effectChannel.send(ComposerUiEffect.Deleted)
            }
            applies -> {
                editingRecord = null
                store.update { it.closed() }
            }
        }
    }

    private fun isCurrentDelete(operation: Long, recordId: String): Boolean {
        val current = store.current()
        return activeDelete == operation && current.isDeleting && current.editingRecordId == recordId
    }

    private fun clearDeletingIfCurrent(operation: Long, recordId: String) {
        if (!isCurrentDelete(operation, recordId)) return
        activeDelete = null
        store.update { it.copy(isDeleting = false) }
    }

    fun onUndo() {
        val undo = pendingUndo ?: return
        pendingUndo = null
        val traceId = TraceId(idGenerator.nextId())
        val failureCode = when (undo) {
            is PendingUndo.Delete -> RECORD_RESTORE_FAILED
            is PendingUndo.SaveNew, is PendingUndo.SaveEdit -> RECORD_UNDO_FAILED
        }
        scope.launch {
            val outcome = runCatching {
                when (undo) {
                    is PendingUndo.SaveNew -> dependencies.undoSave.undoNew(undo.type, undo.id, traceId)
                    is PendingUndo.Delete -> dependencies.restoreRecord(undo.type, undo.id, traceId)
                    is PendingUndo.SaveEdit -> when (val previous = undo.previous) {
                        is HistoryRecord.Glucose ->
                            dependencies.undoSave.undoEdit(previous.reading, traceId)
                        is HistoryRecord.Insulin ->
                            dependencies.undoSave.undoEdit(previous.record, traceId)
                        is HistoryRecord.Meal ->
                            error("Meal rows are read-only until EP02b")
                    }
                }
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null && failure !is DomainError.Storage) {
                logRecordFailure(logger, clock, failureCode, traceId, failure)
            }
        }
    }

    private fun onDeleteFailure(failure: Throwable, traceId: TraceId, applies: Boolean) {
        if (failure !is DomainError.Storage) {
            logRecordFailure(logger, clock, RECORD_DELETE_FAILED, traceId, failure)
        }
        if (applies) store.update { it.copy(isDeleting = false, deleteErrorVisible = true) }
    }

    private sealed interface PendingUndo {
        data class SaveNew(val type: RecordType, val id: String) : PendingUndo

        data class SaveEdit(val previous: HistoryRecord) : PendingUndo

        data class Delete(val type: RecordType, val id: String) : PendingUndo
    }

    private companion object {
        val RECORD_DELETE_FAILED = LogEventCode("ui.record_delete_failed")
        val RECORD_RESTORE_FAILED = LogEventCode("ui.record_restore_failed")
        val RECORD_UNDO_FAILED = LogEventCode("ui.record_undo_failed")
    }
}

private fun HistoryRecord.type(): RecordType = when (this) {
    is HistoryRecord.Glucose -> RecordType.GLUCOSE
    is HistoryRecord.Insulin -> RecordType.INSULIN
    is HistoryRecord.Meal -> error("Meal rows are read-only until EP02b")
}

private fun ComposerUiState.anyFormSaving(): Boolean =
    glucose.isSaving || insulin.isSaving || meal.isSaving

private fun logRecordFailure(
    logger: Logger,
    clock: Clock,
    eventCode: LogEventCode,
    traceId: TraceId,
    failure: Throwable,
) {
    logger.log(
        LogRecord(
            traceId = traceId,
            utcEpochMs = clock.nowUtcEpochMs(),
            severity = Severity.ERROR,
            eventCode = eventCode,
            error = RedactedError.from(failure),
        ),
    )
}
