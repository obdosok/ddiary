package com.ddiary.ui.screen.composer

import com.ddiary.diary.RepeatComponent
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit

/**
 * Replaces the form with a repeat draft of a new record: a new session so a late Save result of the
 * previous form is ignored, and the favourites and recent rows observed again.
 */
internal fun MealFormController.openRepeat(draft: RepeatMealDraft) {
    session += 1
    stopSearch()
    store.updateMeal { MealFormUiState().withRepeat(draft, this) }
    observeFavourites()
    observeQuick()
    val title = draft.text.trim()
    if (draft.components.isEmpty() && title.isNotEmpty()) requestSearch(title)
}

// A draft without components puts its title into the field, never into a hidden name (D186).
private fun MealFormUiState.withRepeat(draft: RepeatMealDraft, controller: MealFormController): MealFormUiState {
    val drafts = draft.components.map {
        it.toDraft(key = controller.nextKey++, formatter = controller.environment.formatter)
    }
    return copy(
        description = if (draft.components.isEmpty()) "" else draft.text,
        search = if (draft.components.isEmpty() && draft.text.isNotBlank()) {
            MealSearchState(focused = true, query = draft.text.trim())
        } else {
            search
        },
        components = drafts,
        pickedNameKeys = if (draft.text.isBlank()) emptySet() else drafts.map { it.key }.toSet(),
        portionFactor = draft.portionFactor,
        duration = draft.duration,
        expandedKey = null,
        errors = emptyMap(),
        noComponentsError = false,
        saveErrorVisible = false,
    )
}

// An unreported macro stays an empty field (no exact value), so Save reports it as required, never 0 g.
internal fun RepeatComponent.toDraft(key: Long, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = gramsPerUnit?.takeIf { naturalUnit != NaturalUnit.G }
    return MealComponentDraft(
        key = key,
        nameText = name,
        countText = formatter.formatCount(unitCount),
        countExact = unitCount,
        unit = naturalUnit,
        carbsText = carbsGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        carbsExact = carbsGramsPerUnit,
        proteinText = proteinGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        proteinExact = proteinGramsPerUnit,
        fatText = fatGramsPerUnit?.let(formatter::formatMacro).orEmpty(),
        fatExact = fatGramsPerUnit,
        gramsPerUnit = grams,
        gramsText = grams?.let { formatter.formatCount(it) }.orEmpty(),
        texture = texture,
        isDish = isDish,
        macroSource = macroSource ?: MacroSource.MANUAL,
    ).withSugarsShare(sugarsShare, formatter).anchoredNow()
}
