package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.MealReading
import com.ddiary.diary.RepeatComponent
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val RECENT_READ_FAILED = LogEventCode("ui.meal_recent_failed")

/**
 * Collects the recent meals while a new entry sheet is open; a read failure leaves the row absent and is
 * logged once (UI spec 0003). Started by `onOpened` and stopped when the sheet closes, like favourites.
 */
internal fun MealFormController.observeRecent() {
    recentJob?.cancel()
    recentJob = environment.scope.launch {
        val failure = runCatching {
            environment.recentMeals.observe().collect { list -> store.updateMeal { it.copy(recent = list) } }
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let {
            logManualGlucoseFailure(
                logger = environment.logger,
                utcEpochMs = environment.time.nowUtcEpochMs(),
                eventCode = RECENT_READ_FAILED,
                traceId = TraceId(environment.idGenerator.nextId()),
                failure = it,
            )
        }
    }
}

internal fun MealFormController.stopRecent() {
    recentJob?.cancel()
    recentJob = null
}

/** A Recent chip on an empty new form: Repeat meal of that meal into this form, keeping the chosen time. */
fun MealFormController.onRecentTapped(reading: MealReading) {
    val composer = store.current()
    if (!editable() || !composer.meal.isEmptyNewForm(editing = composer.editingRecordId != null)) return
    val draft = environment.repeatMeal.repeat(reading)
    store.updateMeal { it.withRepeat(draft, this) }
}

/**
 * Replaces the form with a repeat draft of a new record: a new session so a late Save result of the
 * previous form is ignored, and the favourites and recent rows observed again.
 */
internal fun MealFormController.openRepeat(draft: RepeatMealDraft) {
    session += 1
    stopSuggestions()
    store.updateMeal { MealFormUiState().withRepeat(draft, this) }
    observeFavourites()
    observeRecent()
}

private fun MealFormUiState.withRepeat(draft: RepeatMealDraft, controller: MealFormController) = copy(
    description = draft.text,
    components = draft.components.map {
        it.toDraft(key = controller.nextKey++, formatter = controller.environment.formatter)
    },
    portionFactor = draft.portionFactor,
    duration = draft.duration,
    expandedKey = null,
    errors = emptyMap(),
    noComponentsError = false,
    saveErrorVisible = false,
)

// An unreported macro stays an empty field (no exact value), so Save reports it as required, never 0 g.
private fun RepeatComponent.toDraft(key: Long, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = gramsPerUnit?.takeIf { naturalUnit != NaturalUnit.G }
    return MealComponentDraft(
        key = key,
        nameText = name,
        countText = formatter.formatCount(unitCount),
        countExact = unitCount,
        unit = naturalUnit,
        carbsText = carbsGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        carbsExact = carbsGramsPerUnit,
        proteinText = proteinGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        proteinExact = proteinGramsPerUnit,
        fatText = fatGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        fatExact = fatGramsPerUnit,
        gramsPerUnit = grams,
        gramsText = grams?.let { formatter.formatCount(it) }.orEmpty(),
        texture = texture,
        isDish = isDish,
        macroSource = macroSource ?: MacroSource.MANUAL,
    )
}
