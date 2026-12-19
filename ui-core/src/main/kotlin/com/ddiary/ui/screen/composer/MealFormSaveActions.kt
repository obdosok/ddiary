package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryInput
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.RecordType
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.SuggestTogetherUseCase
import com.ddiary.domain.DomainError
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.photo.MealPhotoSupport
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
            photos = meal.photosToSave(composer.editingRecordId != null),
        )
        writeMeal(TraceId(environment.idGenerator.nextId()), input, composer.editingRecordId)
    }
}

/** A new meal stores its photos; an edit sends the list only when it changed, so an untouched list stays stored. */
private fun MealFormUiState.photosToSave(editing: Boolean): List<PhotoRef>? =
    if (editing && photos == openingPhotos) null else photos

/**
 * "Save without parsing" (D182): the field text becomes the title of a manual meal with no components and unknown
 * carbs. Only offered while the form has no components.
 */
fun MealFormController.onSaveWithoutParsing() {
    val composer = store.current()
    val meal = composer.meal
    val title = meal.search.query.trim()
    if (meal.isSaving || meal.photoBusy || composer.isDeleting) return
    if (meal.components.isNotEmpty() || title.isEmpty()) return
    writeTitleOnly(composer, title)
}

/** Save with no components and a non-blank field: the same write as "Save without parsing" (D186, T04.41). */
internal fun MealFormController.saveTitleOnly(composer: ComposerUiState) {
    val meal = composer.meal
    val title = meal.search.query.trim()
    val unchanged = composer.editingRecordId != null && meal.openingComponents.isEmpty() &&
        title == meal.openingDescription.trim() && meal.portionFactor == meal.openingPortionFactor &&
        meal.duration == meal.openingDuration && meal.photos == meal.openingPhotos &&
        composer.time.selected == composer.time.opening
    if (unchanged) store.update { it.closed() } else writeTitleOnly(composer, title)
}

private fun MealFormController.writeTitleOnly(composer: ComposerUiState, title: String) {
    val meal = composer.meal
    val input = MealEntryInput(
        text = title,
        eventTime = composer.time.selected,
        components = emptyList(),
        portionFactor = meal.portionFactor,
        duration = meal.duration,
        photos = meal.photosToSave(composer.editingRecordId != null),
    )
    writeMeal(TraceId(environment.idGenerator.nextId()), input, composer.editingRecordId)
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
                markAiRequestSaved(store.current().meal, saved.id)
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
    val quickMeals: SuggestQuickMealsUseCase,
    val together: SuggestTogetherUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: Clock,
    val formatter: MealNumberFormatter,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
    val onSaved: (RecordType, String, Boolean) -> Unit,
    val ai: MealAiSupport? = null,
    val photos: MealPhotoSupport? = null,
    val barcode: MealBarcodeSupport? = null,
)
