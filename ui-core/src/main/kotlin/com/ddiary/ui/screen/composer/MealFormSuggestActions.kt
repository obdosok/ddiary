package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private val SUGGEST_FAILED = LogEventCode("ui.meal_suggest_failed")
internal const val DEBOUNCE_MS = 250L
private const val MIN_QUERY_LENGTH = 2

/** Stops both lookups; the sheet closing or reopening must not let a late result reach the next session. */
internal fun MealFormController.stopSuggestions() {
    suggestJob?.cancel()
    suggestJob = null
    componentSearchJob?.cancel()
    componentSearchJob = null
}

internal fun MealFormController.onClosed() {
    stopFavourites()
    stopRecent()
    stopSuggestions()
}

/**
 * Looks up past meals and components for the description. A newer query cancels the older one and
 * a result is applied only while the field still holds the query it answers.
 */
internal fun MealFormController.requestSuggestions(text: String) {
    suggestJob?.cancel()
    val query = text.trim()
    if (query.length < MIN_QUERY_LENGTH) {
        suggestJob = null
        clearSuggestions()
        return
    }
    suggestJob = environment.scope.launch {
        delay(DEBOUNCE_MS)
        val found = guardedLookup { environment.suggestMeals.suggest(query) }
        ensureActive()
        store.updateMeal { meal ->
            when {
                meal.description.trim() != query -> meal
                found == null -> meal.copy(suggestions = MealSuggestionsState())
                else -> meal.copy(suggestions = MealSuggestionsState(query, found.meals, found.components))
            }
        }
    }
}

/** A past meal pick copies its text, components (fresh keys, exact values), portion factor and duration. */
fun MealFormController.onMealSuggestionPicked(record: MealRecord) {
    if (!editable()) return
    suggestJob?.cancel()
    val drafts = record.components.map { it.toDraft(key = nextKey++, formatter = environment.formatter) }
    store.updateMeal {
        it.copy(
            description = record.text,
            components = drafts,
            expandedKey = null,
            errors = emptyMap(),
            unitDialogFor = null,
            portionFactor = record.portionFactor,
            duration = record.duration,
            noComponentsError = false,
            saveErrorVisible = false,
            suggestions = MealSuggestionsState(),
        )
    }
}

/** A component suggestion adds the component with its macro source and texture and expands it. */
fun MealFormController.onComponentSuggestionPicked(component: MealComponent) {
    if (!editable()) return
    suggestJob?.cancel()
    addPickedComponent(component) { it.copy(suggestions = MealSuggestionsState()) }
}

internal fun MealFormController.addPickedComponent(
    component: MealComponent,
    reset: (MealFormUiState) -> MealFormUiState,
) {
    val key = nextKey++
    val draft = component.toDraft(key = key, formatter = environment.formatter).withStartingBasis(environment.formatter)
    store.updateMeal {
        reset(it).copy(
            components = it.components + draft,
            expandedKey = key,
            unitDialogFor = null,
            noComponentsError = false,
            saveErrorVisible = false,
        )
    }
}

private fun MealFormController.clearSuggestions() {
    store.updateMeal {
        if (it.suggestions == MealSuggestionsState()) it else it.copy(suggestions = MealSuggestionsState())
    }
}

// A failed lookup only hides the suggestions; the query text is user input and is never logged.
internal suspend fun <T> MealFormController.guardedLookup(lookup: suspend () -> T): T? {
    val outcome = runCatching { lookup() }
    val failure = outcome.exceptionOrNull() ?: return outcome.getOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = SUGGEST_FAILED,
        traceId = TraceId(environment.idGenerator.nextId()),
        failure = failure,
    )
    return null
}
