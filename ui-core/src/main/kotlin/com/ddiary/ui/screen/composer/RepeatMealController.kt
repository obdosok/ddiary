package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Loads the saved meal of the open editor and hands its repeat draft to the sheet. One load runs at a time,
 * so a double tap does nothing twice, and a result whose editor has closed or changed is dropped.
 */
internal class RepeatMealController(
    private val store: ComposerStateStore,
    private val dependencies: ComposerDependencies,
    private val scope: CoroutineScope,
    private val onDraft: (RepeatMealDraft) -> Unit,
) {
    private var generation = 0L
    private var inFlight = false

    /**
     * The "Repeat meal" chip of the editor and the imported view: unsaved edits go through the discard
     * dialog first, then the saved meal is read by id (UI spec 0004).
     */
    fun onRequested() {
        val snapshot = store.current()
        val allowed = snapshot.editingRecordId != null && snapshot.selectedTab == ComposerTab.MEAL &&
            !snapshot.isBusy() && !snapshot.discardDialogVisible
        when {
            !allowed -> Unit
            snapshot.isDirty() ->
                store.update { it.copy(discardDialogVisible = true, pendingShowOnChart = null, pendingRepeat = true) }
            else -> load(snapshot.editingRecordId)
        }
    }

    fun load(recordId: String?) {
        if (recordId == null || inFlight) return
        inFlight = true
        val mine = ++generation
        scope.launch {
            val outcome = runCatching { dependencies.mealRepository.findActiveById(recordId) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) {
                if (mine == generation) inFlight = false
                throw failure
            }
            if (mine != generation) return@launch
            inFlight = false
            if (failure != null) {
                logManualGlucoseFailure(
                    logger = dependencies.logger,
                    utcEpochMs = dependencies.clock.nowUtcEpochMs(),
                    eventCode = REPEAT_LOAD_FAILED,
                    traceId = TraceId(dependencies.idGenerator.nextId()),
                    failure = failure,
                )
                return@launch
            }
            val current = store.current()
            val reading = outcome.getOrNull()
            if (reading != null && current.isOpen && current.editingRecordId == recordId) {
                onDraft(dependencies.repeatMeal.repeat(reading))
            }
        }
    }

    fun invalidate() {
        generation += 1
        inFlight = false
    }

    private companion object {
        val REPEAT_LOAD_FAILED = LogEventCode("ui.meal_repeat_failed")
    }
}
