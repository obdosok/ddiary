package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealDuration

private const val PORTION_STEP = 0.5

fun MealFormController.onDetailsToggled() = edit { it.copy(detailsExpanded = !it.detailsExpanded) }

fun MealFormController.onPortionFactorChanged(factor: Double) = edit {
    if (factor.isFinite() && factor > 0.0) it.copy(portionFactor = factor, saveErrorVisible = false) else it
}

fun MealFormController.onPortionFactorIncremented() =
    onPortionFactorChanged(store.current().meal.portionFactor + PORTION_STEP)

fun MealFormController.onPortionFactorDecremented() =
    onPortionFactorChanged(store.current().meal.portionFactor - PORTION_STEP)

fun MealFormController.onDurationSelected(duration: MealDuration) = edit {
    it.copy(duration = if (it.duration == duration) null else duration, saveErrorVisible = false)
}
