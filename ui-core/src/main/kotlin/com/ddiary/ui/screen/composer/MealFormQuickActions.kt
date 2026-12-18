package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.MealReading
import com.ddiary.diary.QuickMeal
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val QUICK_READ_FAILED = LogEventCode("ui.meal_quick_failed")

/**
 * Collects the "Usually at this time" chips and the "Recent · repeat" rows from one read while a new entry sheet is
 * open; a read failure leaves both absent and is logged once (UI spec 0003 section 2a).
 */
internal fun MealFormController.observeQuick() {
    quickJob?.cancel()
    quickJob = environment.scope.launch {
        val failure = runCatching {
            environment.quickMeals.observe().collect { suggestions ->
                store.updateMeal { it.copy(quick = suggestions.chips, recent = suggestions.recent) }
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

/** A chip is a ready meal: the same rule as a past-meal pick in search; the form's time never changes. */
fun MealFormController.onQuickMealPicked(quick: QuickMeal) = pickDraft(quick.draft)

/** A Recent row repeats that meal with the same rule as a chip. */
fun MealFormController.onRecentPicked(reading: MealReading) = pickDraft(environment.repeatMeal.repeat(reading))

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
    store.updateMeal { meal ->
        val base = if (meal.components.isEmpty()) {
            meal.copy(description = text, portionFactor = portionFactor, duration = duration)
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
