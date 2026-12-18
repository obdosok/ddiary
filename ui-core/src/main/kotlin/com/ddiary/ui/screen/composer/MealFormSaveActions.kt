package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryInput
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.ObserveRecentMealsUseCase
import com.ddiary.diary.RecordType
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.domain.DomainError
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal fun MealFormController.editable(): Boolean = !store.current().meal.isSaving

internal fun MealFormController.submit(composer: ComposerUiState) {
    val meal = composer.meal
    val checked = meal.components.associate { draft -> draft.key to draft.validationErrors() }
    val firstInvalid = meal.components.firstOrNull { checked.getValue(it.key).hasErrors }
    if (firstInvalid != null) {
        store.updateMeal {
            it.copy(
                errors = checked.filterValues { errors -> errors.hasErrors },
                expandedKey = firstInvalid.key,
                noComponentsError = false,
                saveErrorVisible = false,
            )
        }
    } else if (composer.editingRecordId != null && !meal.differsFromOpening() &&
        composer.time.selected == composer.time.opening
    ) {
        store.update { it.closed() }
    } else {
        val input = MealEntryInput(
            text = meal.mealText(),
            eventTime = composer.time.selected,
            components = meal.components.map { requireNotNull(it.toMealComponentOrNull()) },
            portionFactor = meal.portionFactor,
            duration = meal.duration,
        )
        writeMeal(TraceId(environment.idGenerator.nextId()), input, composer.editingRecordId)
    }
}

private fun MealFormController.writeMeal(traceId: TraceId, input: MealEntryInput, editingId: String?) {
    val writeSession = session
    store.updateMeal {
        it.copy(isSaving = true, noComponentsError = false, errors = emptyMap(), saveErrorVisible = false)
    }
    val scope = environment.scope
    scope.launch {
        val outcome = runCatching {
            if (editingId == null) {
                environment.entryService.log(input, traceId)
            } else {
                environment.entryService.edit(editingId, input, traceId)
            }
        }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || failure is Error) {
            if (writeSession == session) store.updateMeal { it.copy(isSaving = false) }
            throw failure
        }
        if (writeSession != session) {
            if (failure?.isUnexpectedSaveFailure() == true) {
                logMealSaveFailure(failure, traceId)
            }
        } else {
            store.updateMeal { it.copy(isSaving = false) }
            if (failure != null) {
                handleWriteFailure(failure, traceId)
            } else {
                val saved = outcome.getOrThrow()
                environment.onSaved(RecordType.MEAL, saved.id, editingId != null)
                store.update { it.closed() }
                environment.effectChannel.send(ComposerUiEffect.Saved)
            }
        }
    }
}

private fun Throwable.isUnexpectedSaveFailure(): Boolean =
    this !is DomainError.Validation && this !is DomainError.Storage && this !is DomainError.NotFound

private fun MealFormController.handleWriteFailure(failure: Throwable, traceId: TraceId) {
    when (failure) {
        is DomainError.NotFound -> store.update { it.closed() }
        is DomainError.Validation, is DomainError.Storage ->
            store.updateMeal { it.copy(saveErrorVisible = true) }
        else -> {
            logMealSaveFailure(failure, traceId)
            store.updateMeal { it.copy(saveErrorVisible = true) }
        }
    }
}

private fun MealFormController.logMealSaveFailure(failure: Throwable, traceId: TraceId) {
    // A failure the entry service did not log: the form logs it once, redacted (ADR 0008).
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = MEAL_SAVE_FAILED,
        traceId = traceId,
        failure = failure,
    )
}

private val MEAL_SAVE_FAILED = LogEventCode("ui.meal_save_failed")

internal data class MealFormEnvironment(
    val entryService: MealEntryService,
    val favourites: FavouritesUseCase,
    val suggestMeals: SuggestMealsUseCase,
    val recentMeals: ObserveRecentMealsUseCase,
    val quickMeals: SuggestQuickMealsUseCase,
    val repeatMeal: RepeatMealUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: Clock,
    val formatter: MealNumberFormatter,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
    val onSaved: (RecordType, String, Boolean) -> Unit,
)
