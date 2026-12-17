package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealDraft
import com.ddiary.domain.meal.MealDuration

/** Immutable state of the composer's Meal form (UI spec 0003, module spec 0006). */
data class MealFormUiState(
    val description: String = "",
    val components: List<MealComponentDraft> = emptyList(),
    val expandedKey: Long? = null,
    val errors: Map<Long, MealComponentErrors> = emptyMap(),
    val noComponentsError: Boolean = false,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val unitDialogFor: Long? = null,
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
    val detailsExpanded: Boolean = false,
    val openingDescription: String = "",
    val openingComponents: List<MealComponentDraft> = emptyList(),
    val openingPortionFactor: Double = 1.0,
    val openingDuration: MealDuration? = null,
)

internal fun MealFormUiState.differsFromOpening(): Boolean =
    description != openingDescription ||
        components != openingComponents ||
        portionFactor != openingPortionFactor ||
        duration != openingDuration

val MealFormUiState.totalMacros: Macronutrients
    get() = MealDraft(
        name = null,
        components = components.mapNotNull { it.toMealComponentOrNull() },
        portionFactor = portionFactor,
    ).totalMacros

fun MealFormUiState.componentCarbs(key: Long): Double? {
    val draft = components.firstOrNull { it.key == key }
    val component = draft?.toMealComponentOrNull()
    return component?.let {
        MealDraft(
            components = listOf(it),
            portionFactor = portionFactor,
        ).totalMacros.carbsGrams
    }
}
