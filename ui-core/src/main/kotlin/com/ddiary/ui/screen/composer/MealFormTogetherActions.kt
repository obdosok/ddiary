package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.TogetherSuggestion
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val TOGETHER_READ_FAILED = LogEventCode("ui.meal_together_failed")

/**
 * Recomputes the "Usually together with ..." rows for the added names; no names clear them. A read failure leaves
 * the rows absent and is logged once (UI spec 0003 section 2a).
 */
internal fun MealFormController.refreshTogether(addedNames: List<String>) {
    togetherJob?.cancel()
    if (addedNames.isEmpty()) {
        togetherJob = null
        store.updateMeal { if (it.together.isEmpty()) it else it.copy(together = emptyList()) }
        return
    }
    togetherJob = environment.scope.launch {
        val failure = runCatching {
            val rows = environment.together.observe(addedNames).first()
            store.updateMeal { it.copy(together = rows) }
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let {
            store.updateMeal { meal -> meal.copy(together = emptyList()) }
            logManualGlucoseFailure(
                logger = environment.logger,
                utcEpochMs = environment.time.nowUtcEpochMs(),
                eventCode = TOGETHER_READ_FAILED,
                traceId = TraceId(environment.idGenerator.nextId()),
                failure = it,
            )
        }
    }
}

internal fun MealFormController.stopTogether() {
    togetherJob?.cancel()
    togetherJob = null
}

/** A tap appends the suggested name as a component with its last known amount, like a Repeat pick. */
fun MealFormController.onTogetherPicked(suggestion: TogetherSuggestion) {
    if (!editable()) return
    stopSearch()
    val draft = suggestion.component.toDraft(key = nextKey++, formatter = environment.formatter)
    applyMealPick(text = "", drafts = listOf(draft), portionFactor = 1.0, duration = null)
}
