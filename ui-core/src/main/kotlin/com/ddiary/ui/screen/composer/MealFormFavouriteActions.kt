package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val FAVOURITES_READ_FAILED = LogEventCode("ui.meal_favourites_failed")
private val FAVOURITE_WRITE_FAILED = LogEventCode("ui.meal_favourite_failed")

/**
 * Collects the favourites list while a new entry sheet is open; a read failure leaves the list empty
 * (UI spec 0003). Started by `onOpened` and stopped when the sheet closes or the chips are hidden.
 */
internal fun MealFormController.observeFavourites() {
    favouritesJob?.cancel()
    favouritesJob = environment.scope.launch {
        val failure = runCatching {
            environment.favourites.observeFavourites().collect { list ->
                store.updateMeal { it.copy(favourites = list) }
            }
        }.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let { logFavouriteFailure(FAVOURITES_READ_FAILED, TraceId(environment.idGenerator.nextId()), it) }
    }
}

internal fun MealFormController.stopFavourites() {
    favouritesJob?.cancel()
    favouritesJob = null
}

/** A favourite chip on an empty new form: copies its text, components (new keys) and portion factor. */
fun MealFormController.onFavouriteTapped(favourite: Favourite) {
    val composer = store.current()
    if (!editable() || !composer.meal.isEmptyNewForm(editing = composer.editingRecordId != null)) return
    val drafts = favourite.components.map { component ->
        component.toDraft(key = nextKey++, formatter = environment.formatter)
    }
    store.updateMeal {
        it.copy(
            description = favourite.name,
            components = drafts,
            portionFactor = favourite.portionFactor,
            noComponentsError = false,
        )
    }
}

/** The star: pins an unpinned component (after it validates) or unpins a favourite one; one TraceId per tap. */
fun MealFormController.onFavouriteToggled(key: Long) {
    val composer = store.current()
    val draft = composer.meal.components.firstOrNull { it.key == key } ?: return
    if (!editable() || key in favouritesInFlight) return
    if (composer.meal.hasComponentFavourite(draft.nameText)) {
        val name = draft.nameText.trim()
        launchFavouriteWrite(key) { traceId -> environment.favourites.unpin(FavouriteKind.COMPONENT, name, traceId) }
    } else {
        val component = draft.toMealComponentOrNull()
        if (component == null) {
            showComponentErrors(draft)
        } else {
            launchFavouriteWrite(key) { traceId -> environment.favourites.pinComponent(component, traceId) }
        }
    }
}

/** The editor chip: pins the saved meal as a whole, or unpins it; the name follows `FavouritesUseCase.pinMeal`. */
fun MealFormController.onMealFavouriteToggled() {
    val composer = store.current()
    val id = composer.editingRecordId
    val name = composer.meal.mealFavouriteName()
    val blocked = composer.selectedTab != ComposerTab.MEAL || composer.isDeleting || !editable() ||
        MEAL_FAVOURITE_KEY in favouritesInFlight
    if (id == null || name == null || blocked) return
    if (composer.meal.hasMealFavourite()) {
        launchFavouriteWrite(MEAL_FAVOURITE_KEY) { traceId ->
            environment.favourites.unpin(FavouriteKind.MEAL, name, traceId)
        }
    } else {
        launchFavouriteWrite(MEAL_FAVOURITE_KEY) { traceId -> environment.favourites.pinMeal(id, traceId) }
    }
}

// Component keys start at 1, so a negative key never collides with a component star in flight.
private const val MEAL_FAVOURITE_KEY = -1L

private fun MealFormController.launchFavouriteWrite(key: Long, write: suspend (TraceId) -> Unit) {
    val traceId = TraceId(environment.idGenerator.nextId())
    favouritesInFlight += key
    environment.scope.launch {
        try {
            val failure = runCatching { write(traceId) }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null && !failure.isLoggedByFavouritesUseCase()) {
                logFavouriteFailure(FAVOURITE_WRITE_FAILED, traceId, failure)
            }
        } finally {
            favouritesInFlight -= key
        }
    }
}

// Same errors as Save shows for this component; the star never pins an invalid draft.
private fun MealFormController.showComponentErrors(draft: MealComponentDraft) {
    val errors = draft.validationErrors()
    store.updateMeal {
        it.copy(
            errors = if (errors.hasErrors) it.errors + (draft.key to errors) else it.errors - draft.key,
            expandedKey = draft.key,
        )
    }
}

// FavouritesUseCase logs storage failures with the same TraceId; the form logs the rest once.
private fun Throwable.isLoggedByFavouritesUseCase(): Boolean =
    this is DomainError.Storage || this is DomainError.Validation || this is DomainError.NotFound

private fun MealFormController.logFavouriteFailure(eventCode: LogEventCode, traceId: TraceId, failure: Throwable) {
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = eventCode,
        traceId = traceId,
        failure = failure,
    )
}

// Exact doubles are copied so Save and the totals use the stored values; text only shows them.
internal fun MealComponent.toDraft(key: Long, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = gramsPerUnit?.takeIf { naturalUnit != NaturalUnit.G }
    return MealComponentDraft(
        key = key,
        nameText = name,
        countText = formatter.formatCount(unitCount),
        countExact = unitCount,
        unit = naturalUnit,
        carbsText = formatter.formatMacro(macrosPerUnit.carbsGrams),
        carbsExact = macrosPerUnit.carbsGrams,
        proteinText = formatter.formatMacro(macrosPerUnit.proteinGrams),
        proteinExact = macrosPerUnit.proteinGrams,
        fatText = formatter.formatMacro(macrosPerUnit.fatGrams),
        fatExact = macrosPerUnit.fatGrams,
        gramsPerUnit = grams,
        gramsText = grams?.let { formatter.formatCount(it) }.orEmpty(),
        texture = texture,
        isDish = isDish,
        // Favourites are pinned from drafts, which always carry a source; manual is a new component's default.
        macroSource = macroSource ?: MacroSource.MANUAL,
    )
}
