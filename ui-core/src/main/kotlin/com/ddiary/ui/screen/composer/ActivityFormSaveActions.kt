package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.ActivityInput
import com.ddiary.domain.DomainError
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * Save of the Activity form: one manual session through the entry service, or the edit of the
 * opened one; a storage failure keeps every value (docs/specs/ui/0018-activity-band-and-manual-activity.md
 * section 3).
 */
class ActivityFormSaveActions internal constructor(
    private val store: ComposerStateStore,
    private val environment: ActivityFormEnvironment,
) {
    fun onSaveClicked() {
        val snapshot = store.current()
        val activity = snapshot.activity
        val valid = validMinutes(snapshot)
        if (activity.isSaving || snapshot.isDeleting || valid == null) return
        val recordId = snapshot.editingRecordId
        val unchanged = !activity.differsFromOpening() && snapshot.time.selected == snapshot.time.opening
        if (recordId != null && unchanged) {
            store.update { it.closed() }
            return
        }
        val values = activity.values
        val input = ActivityInput(
            type = values.type,
            start = snapshot.time.selected,
            durationMinutes = valid,
            intensity = values.intensity,
            note = values.note.takeIf { it.isNotBlank() },
        )
        save(recordId, input)
    }

    private fun validMinutes(snapshot: ComposerUiState): Int? =
        (snapshot.activity.values.validate(snapshot.time.selected, environment.time.nowUtcEpochMs())
            as? ActivityValidation.Valid)?.minutes

    private fun save(recordId: String?, input: ActivityInput) {
        updateActivity { it.copy(isSaving = true, saveErrorVisible = false) }
        val traceId = TraceId(environment.idGenerator.nextId())
        val previous = store.current().activity.session
        environment.scope.launch {
            val outcome = runCatching {
                if (recordId == null) {
                    environment.ports.entryService.save(input, traceId)
                } else {
                    environment.ports.entryService.edit(recordId, input, traceId)
                }
            }
            updateActivity { it.copy(isSaving = false) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure == null) {
                environment.onSaved(outcome.getOrThrow().id, previous.takeIf { recordId != null })
                store.update { it.closed() }
                environment.effectChannel.send(ComposerUiEffect.Saved)
            } else {
                onSaveFailure(failure, traceId)
            }
        }
    }

    private fun onSaveFailure(failure: Throwable, traceId: TraceId) {
        when (failure) {
            is DomainError.NotFound -> store.update { it.closed() }
            is DomainError.Validation, is DomainError.Storage -> updateActivity { it.copy(saveErrorVisible = true) }
            else -> {
                // A failure the entry service did not log: the form logs it once, redacted (ADR 0008).
                environment.logFailure(SAVE_FAILED, traceId, failure)
                updateActivity { it.copy(saveErrorVisible = true) }
            }
        }
    }

    private fun updateActivity(transform: (ActivityFormUiState) -> ActivityFormUiState) {
        store.update { it.copy(activity = transform(it.activity)) }
    }

    private companion object {
        val SAVE_FAILED = LogEventCode("ui.activity_save_failed")
    }
}
