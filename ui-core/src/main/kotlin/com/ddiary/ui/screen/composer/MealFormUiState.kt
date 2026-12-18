package com.ddiary.ui.screen.composer

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.MealReading
import com.ddiary.diary.mealTextOrAuto
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealDraft
import com.ddiary.domain.meal.MealDuration

/** Immutable state of the composer's Meal form (UI spec 0003, module spec 0006). */
data class MealFormUiState(
    /** The optional meal name; blank means the name is built from the component names on save. */
    val description: String = "",
    val components: List<MealComponentDraft> = emptyList(),
    val favourites: List<Favourite> = emptyList(),
    val recent: List<MealReading> = emptyList(),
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
    val search: MealSearchState = MealSearchState(),
)

/** Favourite chips show only on an empty new form (UI spec 0003 section 2). */
internal fun MealFormUiState.isEmptyNewForm(editing: Boolean): Boolean =
    !editing && components.isEmpty() && description.isEmpty()

/** The text saved for the meal and shown as the name placeholder: the typed name, else the component names. */
internal fun MealFormUiState.mealText(): String =
    mealTextOrAuto(description, components.map { it.nameText.trim() })

/** The star reads "In favourites" when a component favourite has the same normalized name. */
internal fun MealFormUiState.hasComponentFavourite(name: String): Boolean {
    val key = Favourite.nameKey(name)
    return favourites.any { it.kind == FavouriteKind.COMPONENT && Favourite.nameKey(it.name) == key }
}

/** A favourite needs a non-blank name: the saved text, else the saved component names (`pinMeal`). */
internal fun MealFormUiState.mealFavouriteName(): String? =
    openingDescription.takeIf { it.isNotBlank() }
        ?: openingComponents.joinToString(", ") { it.nameText }.takeIf { it.isNotBlank() }

internal fun MealFormUiState.hasMealFavourite(): Boolean {
    val key = Favourite.nameKey(mealFavouriteName() ?: return false)
    return favourites.any { it.kind == FavouriteKind.MEAL && Favourite.nameKey(it.name) == key }
}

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

/** This component's macros with the whole-meal factor, or null while a value is missing. */
internal fun MealFormUiState.componentMacros(key: Long): Macronutrients? {
    val component = components.firstOrNull { it.key == key }?.toMealComponentOrNull() ?: return null
    return MealDraft(components = listOf(component), portionFactor = portionFactor).totalMacros
}

/** The component whose sheet is open, if it still exists. */
internal fun MealFormUiState.openComponent(): MealComponentDraft? =
    expandedKey?.let { key -> components.firstOrNull { it.key == key } }
