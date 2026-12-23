package com.ddiary.ui.screen.composer

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.QuickMeal
import com.ddiary.diary.TogetherSuggestion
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
    val quick: List<QuickMeal> = emptyList(),
    val together: List<TogetherSuggestion> = emptyList(),
    val expandedKey: Long? = null,
    val errors: Map<Long, MealComponentErrors> = emptyMap(),
    val noComponentsError: Boolean = false,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val unitDialogFor: Long? = null,
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
    val detailsOpen: Boolean = false,
    val openingDescription: String = "",
    val openingComponents: List<MealComponentDraft> = emptyList(),
    val openingPortionFactor: Double = 1.0,
    val openingDuration: MealDuration? = null,
    val search: MealSearchState = MealSearchState(),
    val ai: MealAiState = MealAiState(),
    /** Up to [MAX_MEAL_PHOTOS] stored photos in capture order; the first is the cover (T04.33, D187). */
    val photos: List<PhotoRef> = emptyList(),
    val openingPhotos: List<PhotoRef> = emptyList(),
    /** A photo is being read and stored; no other photo change or Save runs meanwhile. */
    val photoBusy: Boolean = false,
    val barcode: MealBarcodeState = MealBarcodeState(),
    /** The components of the picked or repeated meal whose name [description] is; empty for a typed or saved name. */
    val pickedNameKeys: Set<Long> = emptySet(),
)

/** A picked meal's name goes back to the automatic one once none of that meal's components is left (T10.89). */
internal fun MealFormUiState.withoutStalePickedName(): MealFormUiState =
    if (pickedNameKeys.isEmpty() || components.any { it.key in pickedNameKeys }) {
        this
    } else {
        copy(description = "", pickedNameKeys = emptySet())
    }

/** The text saved for the meal and shown as the name placeholder: the typed name, else the component names. */
internal fun MealFormUiState.mealText(): String =
    mealTextOrAuto(description, components.map { it.nameText.trim() })

/** The star reads "In favourites" when a component favourite has the same normalized name. */
internal fun MealFormUiState.hasComponentFavourite(name: String): Boolean {
    val key = Favourite.nameKey(name)
    return favourites.any { it.kind == FavouriteKind.COMPONENT && Favourite.nameKey(it.name) == key }
}

/**
 * A favourite needs components and a non-blank name: the saved text, else the saved component names (`pinMeal`);
 * a title-only meal has none until it has carbs (D186).
 */
internal fun MealFormUiState.mealFavouriteName(): String? =
    if (openingComponents.isEmpty()) {
        null
    } else {
        openingDescription.takeIf { it.isNotBlank() }
            ?: openingComponents.joinToString(", ") { it.nameText }.takeIf { it.isNotBlank() }
    }

internal fun MealFormUiState.hasMealFavourite(): Boolean {
    val key = Favourite.nameKey(mealFavouriteName() ?: return false)
    return favourites.any { it.kind == FavouriteKind.MEAL && Favourite.nameKey(it.name) == key }
}

internal fun MealFormUiState.differsFromOpening(): Boolean =
    description != openingDescription ||
        components != openingComponents ||
        portionFactor != openingPortionFactor ||
        duration != openingDuration ||
        photos != openingPhotos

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

// The editor of a title-only meal shows its title in the field, so the field text is the title, not a food
// search (D186).
internal fun MealFormUiState.retypedTitleOrDescription(): String =
    if (isTitleOnlyEditor()) {
        search.query.trim().ifEmpty { description }
    } else {
        description
    }
