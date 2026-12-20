package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivitySession
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Delete of one activity session, from the editor or the chart marker menu: a confirmation first,
 * then the entry service; a manual session is deleted and an imported one is only hidden, and the
 * snackbar "Undo" restores it (docs/specs/ui/0018-activity-band-and-manual-activity.md sections 4 and 5;
 * docs/spec.md 4.3).
 */
class ActivityFormDeleteActions internal constructor(
    private val store: ComposerStateStore,
    private val environment: ActivityFormEnvironment,
    private val formatTime: (EventTime) -> String,
) {
    private val requestState = MutableStateFlow<ActivityDeleteRequest?>(null)
    private var busy = false

    val request: StateFlow<ActivityDeleteRequest?> = requestState.asStateFlow()

    fun onDeleteRequested(sessionId: String) {
        val snapshot = store.current()
        if (busy || snapshot.isDeleting || snapshot.activity.isSaving) return
        environment.scope.launch {
            val outcome = runCatching { environment.ports.repository.findActiveById(sessionId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                environment.logFailure(LOAD_FAILED, TraceId(environment.idGenerator.nextId()), failure)
                return@launch
            }
            outcome.getOrNull()?.let { session ->
                requestState.value = ActivityDeleteRequest(session.id, session.toDeletePrompt(formatTime))
            }
        }
    }

    fun onDismissed() {
        requestState.value = null
    }

    fun onConfirmed() {
        val target = requestState.value?.sessionId
        if (target == null || busy) return
        busy = true
        requestState.value = null
        val inEditor = store.current().editingRecordId == target
        if (inEditor) store.update { it.copy(isDeleting = true, deleteErrorVisible = false) }
        val traceId = TraceId(environment.idGenerator.nextId())
        environment.scope.launch {
            val outcome = try {
                runCatching { environment.ports.entryService.delete(target, traceId) }
            } finally {
                busy = false
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            when (failure) {
                null -> {
                    environment.onDeleted(target)
                    closeEditorOf(target)
                    environment.effectChannel.send(ComposerUiEffect.Deleted)
                }
                is DomainError.NotFound -> closeEditorOf(target)
                else -> onFailure(failure, traceId, target)
            }
        }
    }

    private fun onFailure(failure: Throwable, traceId: TraceId, target: String) {
        if (failure !is DomainError.Storage) environment.logFailure(DELETE_FAILED, traceId, failure)
        store.update {
            if (it.editingRecordId == target) it.copy(isDeleting = false, deleteErrorVisible = true) else it
        }
    }

    private fun closeEditorOf(target: String) {
        store.update { if (it.editingRecordId == target) it.closed() else it }
    }

    private companion object {
        val LOAD_FAILED = LogEventCode("ui.activity_load_failed")
        val DELETE_FAILED = LogEventCode("ui.activity_delete_failed")
    }
}

internal fun ActivitySession.toDeletePrompt(formatTime: (EventTime) -> String) = DeleteRecordPrompt.Activity(
    type = type,
    minutes = ((endUtcMs - start.utcEpochMs) / MS_PER_MINUTE).toInt(),
    timeText = formatTime(start),
    source = source,
)
