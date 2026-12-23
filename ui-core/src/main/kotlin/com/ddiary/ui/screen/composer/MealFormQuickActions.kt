package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.QuickMeal
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val QUICK_READ_FAILED = LogEventCode("ui.meal_quick_failed")

/**
 * Collects the "Repeat" list while a new entry sheet is open; a read failure leaves it absent and is logged once
 * (UI spec 0003 section 2a).
 */
internal fun MealFormController.observeQuick() {
    quickJob?.cancel()
    quickJob = environment.scope.launch {
        val failure = runCatching {
            environment.quickMeals.observe().collect { suggestions ->
                store.updateMeal { it.copy(quick = suggestions) }
            }
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let {
            logManualGlucoseFailure(
                logger = environment.logger,
                utcEpochMs = environment.time.nowUtcEpochMs(),
                eventCode = QUICK_READ_FAILED,
                traceId = TraceId(environment.idGenerator.nextId()),
                failure = it,
            )
        }
    }
}

internal fun MealFormController.stopQuick() {
    quickJob?.cancel()
    quickJob = null
}

/** A row is a ready meal: the same rule as a past-meal pick in search; the form's time never changes. */
fun MealFormController.onQuickMealPicked(quick: QuickMeal) = pickDraft(quick.draft)

private fun MealFormController.pickDraft(draft: RepeatMealDraft) {
    if (!editable()) return
    stopSearch()
    val drafts = draft.components.map { it.toDraft(key = nextKey++, formatter = environment.formatter) }
    applyMealPick(draft.text, drafts, draft.portionFactor, draft.duration)
}

/** Fills an empty form with the meal's name, factor and duration, or appends only its components. */
internal fun MealFormController.applyMealPick(
    text: String,
    drafts: List<MealComponentDraft>,
    portionFactor: Double,
    duration: MealDuration?,
) {
    if (drafts.isEmpty()) {
        fillFieldWithTitle(text)
        return
    }
    store.updateMeal { meal ->
        val base = if (meal.components.isEmpty()) {
            // A typed or saved name stays; only a blank or an earlier picked one gives way (T10.89).
            val keepsName = meal.description.isNotBlank() && meal.pickedNameKeys.isEmpty()
            meal.copy(
                description = if (keepsName) meal.description else text,
                pickedNameKeys = if (keepsName || text.isBlank()) emptySet() else drafts.map { it.key }.toSet(),
                portionFactor = portionFactor,
                duration = duration,
            )
        } else {
            meal
        }
        base.copy(
            components = meal.components + drafts,
            expandedKey = null,
            errors = emptyMap(),
            unitDialogFor = null,
            noComponentsError = false,
            saveErrorVisible = false,
            search = MealSearchState(),
        )
    }
}

/**
 * A meal without components (title-only or carb-less imported) puts its title into the search field with the inline
 * results and "Save without parsing"; the name, factor, and duration of the form stay untouched (D186).
 */
private fun MealFormController.fillFieldWithTitle(text: String) {
    val title = text.trim()
    if (title.isEmpty()) return
    store.updateMeal {
        it.copy(
            expandedKey = null,
            errors = emptyMap(),
            unitDialogFor = null,
            noComponentsError = false,
            saveErrorVisible = false,
            search = MealSearchState(focused = true, query = title),
        )
    }
    requestSearch(title)
}
