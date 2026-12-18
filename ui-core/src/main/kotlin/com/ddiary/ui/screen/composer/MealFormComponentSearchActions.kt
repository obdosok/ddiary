package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

fun MealFormController.onComponentSearchOpened() {
    if (!editable()) return
    store.updateMeal { it.copy(componentSearch = ComponentSearchState(open = true)) }
    requestComponentSearch("")
}

fun MealFormController.onComponentSearchChanged(text: String) {
    if (!editable()) return
    store.updateMeal { it.copy(componentSearch = it.componentSearch.copy(query = text)) }
    requestComponentSearch(text)
}

fun MealFormController.onComponentSearchClosed() {
    componentSearchJob?.cancel()
    componentSearchJob = null
    store.updateMeal { it.copy(componentSearch = ComponentSearchState()) }
}

fun MealFormController.onComponentSearchPicked(component: MealComponent) {
    if (!editable()) return
    componentSearchJob?.cancel()
    addPickedComponent(component) { it.copy(componentSearch = ComponentSearchState()) }
}

/** "Add «text» as a new component": an empty component with that name, as the plain name field did. */
fun MealFormController.onComponentSearchNewPicked() {
    val name = store.current().meal.componentSearch.query
    if (name.isBlank()) return
    onComponentSearchClosed()
    onComponentAdded(name)
}

private fun MealFormController.requestComponentSearch(text: String) {
    componentSearchJob?.cancel()
    val query = text.trim()
    componentSearchJob = environment.scope.launch {
        if (query.isNotEmpty()) delay(DEBOUNCE_MS)
        val found = guardedLookup { environment.suggestMeals.searchComponents(query) }
        ensureActive()
        store.updateMeal { meal ->
            val search = meal.componentSearch
            if (!search.open || search.query.trim() != query) {
                meal
            } else {
                meal.copy(componentSearch = search.copy(results = found.orEmpty(), resultsQuery = query))
            }
        }
    }
}


