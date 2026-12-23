package com.ddiary.ui.screen.composer

import com.ddiary.diary.importedPortion
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal const val DEBOUNCE_MS = 250L

/** Stops the lookup; the sheet closing or reopening must not let a late result reach the next session. */
internal fun MealFormController.stopSearch() {
    searchJob?.cancel()
    searchJob = null
}

internal fun MealFormController.onClosed() {
    closeEpoch += 1
    stopFavourites()
    stopQuick()
    stopSearch()
    stopAi()
    stopBarcode()
}

/** The field gained or lost focus: results show while focused or with text; an empty unfocused field is idle. */
fun MealFormController.onSearchFocusChanged(focused: Boolean) {
    if (!editable()) return
    val before = store.current().meal.search
    if (focused == before.focused) return
    if (focused) {
        store.updateMeal { it.copy(search = it.search.copy(focused = true)) }
        if (!before.active) requestSearch(before.query)
    } else if (before.query.isEmpty()) {
        onSearchClosed()
    } else {
        store.updateMeal { it.copy(search = it.search.copy(focused = false)) }
    }
}

fun MealFormController.onSearchChanged(text: String) {
    if (!editable()) return
    store.updateMeal { it.copy(search = it.search.copy(query = text)) }
    requestSearch(text)
}

/** Clear or back: the form stays as it was and the field is idle again. */
fun MealFormController.onSearchClosed() {
    stopSearch()
    store.updateMeal { it.copy(search = MealSearchState()) }
}

/**
 * One lookup for the inline search (the `:diary` use case owns ranking). A newer query cancels the older one and a
 * result is applied only while the field still holds the query it answers.
 */
internal fun MealFormController.requestSearch(text: String) {
    searchJob?.cancel()
    val query = text.trim()
    searchJob = environment.scope.launch {
        if (query.isNotEmpty()) delay(DEBOUNCE_MS)
        val found = guardedLookup { environment.suggestMeals.search(query) }
        ensureActive()
        store.updateMeal { meal ->
            val search = meal.search
            if (!search.active || search.query.trim() != query) {
                meal
            } else {
                meal.copy(
                    search = search.copy(
                        meals = found?.meals.orEmpty(),
                        components = found?.components.orEmpty(),
                        resultsQuery = query,
                    ),
                )
            }
        }
    }
}

/**
 * A past meal pick: on an empty form it copies the name, components (fresh keys, exact values) and duration; otherwise
 * it appends the components and keeps the form's factor, duration and name. The amounts take the saved meal's factor
 * (D454). An imported meal without components becomes one portion named after it, as in the Repeat list.
 */
fun MealFormController.onSearchMealPicked(record: MealRecord) {
    if (!editable()) return
    stopSearch()
    val drafts = if (record.isImported && record.components.isEmpty()) {
        listOfNotNull(record.importedPortion()).map { it.toDraft(key = nextKey++, formatter = environment.formatter) }
    } else {
        record.components.map {
            it.scale(record.portionFactor).toDraft(key = nextKey++, formatter = environment.formatter)
        }
    }
    applyMealPick(record.text, drafts, record.duration)
}

/** A component pick adds it with its macro source and texture and opens its sheet. */
fun MealFormController.onSearchComponentPicked(component: MealComponent) {
    if (!editable()) return
    stopSearch()
    addPickedComponent(component) { it.copy(search = MealSearchState()) }
}

/** "New food «query»": an empty component with that name, as the plain name field did. */
fun MealFormController.onSearchNewPicked() {
    val name = store.current().meal.search.query
    if (name.isBlank()) return
    onSearchClosed()
    onComponentAdded(name)
}

internal fun MealFormController.addPickedComponent(
    component: MealComponent,
    reset: (MealFormUiState) -> MealFormUiState,
) {
    val key = nextKey++
    val draft = component.toDraft(key = key, formatter = environment.formatter).withStartingBasis(environment.formatter)
    store.updateMeal {
        reset(it).copy(
            description = it.retypedTitleOrDescription(),
            components = it.components + draft,
            expandedKey = key,
            unitDialogFor = null,
            noComponentsError = false,
            saveErrorVisible = false,
        )
    }
}
