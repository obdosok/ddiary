package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.domain.SourceId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Opens the editor for one manual session; an imported or missing session is not editable
 * (docs/specs/ui/0018-activity-band-and-manual-activity.md sections 4.3 and 5).
 */
class ActivityFormEditActions internal constructor(
    private val store: ComposerStateStore,
    private val environment: ActivityFormEnvironment,
) {
    private var loadJob: Job? = null

    fun onEditOpened(sessionId: String) {
        loadJob?.cancel()
        environment.editorHooks.onOpening()
        loadJob = environment.scope.launch {
            val outcome = runCatching { environment.ports.repository.findActiveById(sessionId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                environment.logFailure(LOAD_FAILED, TraceId(environment.idGenerator.nextId()), failure)
                return@launch
            }
            val session = outcome.getOrNull()?.takeIf { it.source == SourceId.MANUAL } ?: return@launch
            environment.editorHooks.onLoaded()
            val now = environment.time.nowEventTime()
            store.update { environment.editorHooks.freshState(now).openedForSession(session, now) }
        }
    }

    /** Stops a pending load when another editor or a new record opens. */
    fun cancelLoad() {
        loadJob?.cancel()
    }

    private companion object {
        val LOAD_FAILED = LogEventCode("ui.activity_load_failed")
    }
}
