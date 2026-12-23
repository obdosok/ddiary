package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.NaturalUnit

/** A title-only editor's field holds the title too (D186), so they stay the same until the field is retyped. */
fun MealFormController.onDescriptionChanged(text: String) {
    val meal = store.current().meal
    val query = meal.search.query
    val synced = meal.isTitleOnlyEditor() && (query == meal.description || query.isBlank())
    edit {
        it.copy(
            description = text,
            pickedNameKeys = emptySet(),
            search = if (synced) it.search.copy(query = text) else it.search,
            saveErrorVisible = false,
        )
    }
    if (synced) requestSearch(text)
}

fun MealFormController.onComponentNameChanged(key: Long, text: String) =
    changeComponent(key, { it.copy(name = null) }) { it.copy(nameText = text) }

fun MealFormController.onComponentCountChanged(key: Long, text: String) =
    changeComponent(key, { it.copy(count = null) }) {
        it.copy(countText = text, countExact = null)
    }

fun MealFormController.onComponentCarbsChanged(key: Long, text: String) =
    changeComponent(key, { it.copy(carbs = null, sugars = null, overWeight = null) }) {
        it.copy(carbsText = text, carbsExact = null).anchoredNow()
    }

fun MealFormController.onComponentProteinChanged(key: Long, text: String) =
    changeComponent(key, { it.copy(protein = null, overWeight = null) }) {
        it.copy(proteinText = text, proteinExact = null).anchoredNow()
    }

fun MealFormController.onComponentFatChanged(key: Long, text: String) =
    changeComponent(key, { it.copy(fat = null, overWeight = null) }) {
        it.copy(fatText = text, fatExact = null).anchoredNow()
    }

fun MealFormController.onComponentCountIncremented(key: Long) = stepCount(key, direction = 1)

fun MealFormController.onComponentCountDecremented(key: Long) = stepCount(key, direction = -1)

internal fun MealFormController.changeComponent(
    key: Long,
    clearError: (MealComponentErrors) -> MealComponentErrors,
    transform: (MealComponentDraft) -> MealComponentDraft,
) = edit { meal -> meal.editComponent(key, clearError, transform = transform) }

private fun MealFormController.stepCount(key: Long, direction: Int) {
    val draft = store.current().meal.components.firstOrNull { it.key == key }
    val current = draft?.countValue()?.takeIf { it.isFinite() }
    if (draft != null && current != null) {
        val step = if (draft.unit == NaturalUnit.G || draft.unit == NaturalUnit.ML) {
            STEP_GRAMS_OR_ML
        } else {
            STEP_COUNTED
        }
        val next = current + step * direction
        if (next.isFinite() && next > 0.0) {
            this.edit { meal ->
                meal.editComponent(key, { it.copy(count = null) }) {
                    it.copy(
                        countText = environment.formatter.formatCount(next),
                        countExact = next,
                    )
                }
            }
        }
    }
}

private const val STEP_GRAMS_OR_ML = 10.0
private const val STEP_COUNTED = 0.5
