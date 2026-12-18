package com.ddiary.ui.screen.composer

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
    stopFavourites()
    stopRecent()
    stopSearch()
}

fun MealFormController.onSearchOpened() {
    if (!editable()) return
    store.updateMeal { it.copy(search = MealSearchState(open = true)) }
    requestSearch("")
}

fun MealFormController.onSearchChanged(text: String) {
    if (!editable()) return
    store.updateMeal { it.copy(search = it.search.copy(query = text)) }
    requestSearch(text)
}

/** Cancel or back: the form stays as it was. */
fun MealFormController.onSearchClosed() {
    stopSearch()
    store.updateMeal { it.copy(search = MealSearchState()) }
}

/**
 * One lookup for the search page (the `:diary` use case owns ranking). A newer query cancels the older one and a
 * result is applied only while the field still holds the query it answers.
 */
private fun MealFormController.requestSearch(text: String) {
    searchJob?.cancel()
    val query = text.trim()
    searchJob = environment.scope.launch {
        if (query.isNotEmpty()) delay(DEBOUNCE_MS)
        val found = guardedLookup { environment.suggestMeals.search(query) }
        ensureActive()
        store.updateMeal { meal ->
            val search = meal.search
            if (!search.open || search.query.trim() != query) {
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
 * A past meal pick: on an empty form it copies the name, components (fresh keys, exact values), portion factor and
 * duration; otherwise it appends the components and keeps the form's factor, duration and name.
 */
fun MealFormController.onSearchMealPicked(record: MealRecord) {
    if (!editable()) return
    stopSearch()
    val drafts = record.components.map { it.toDraft(key = nextKey++, formatter = environment.formatter) }
    store.updateMeal { meal ->
        val base = if (meal.components.isEmpty()) {
            meal.copy(description = record.text, portionFactor = record.portionFactor, duration = record.duration)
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
            components = it.components + draft,
            expandedKey = key,
            unitDialogFor = null,
            noComponentsError = false,
            saveErrorVisible = false,
        )
    }
}
