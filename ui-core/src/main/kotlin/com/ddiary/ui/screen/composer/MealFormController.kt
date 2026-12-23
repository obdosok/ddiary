package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import kotlinx.coroutines.Job

/** Meal-form actions: drafts, unit conversion, validation and Save (UI spec 0003). */
class MealFormController internal constructor(
    internal val store: ComposerStateStore,
    internal val environment: MealFormEnvironment,
) {
    internal var nextKey = 1L
    internal var session = 0L

    /** Bumped on close: a late photo result is dropped, an in-flight Save is not (UI spec 0003 section 9). */
    internal var closeEpoch = 0L
    internal var favouritesJob: Job? = null
    internal var quickJob: Job? = null
    internal var searchJob: Job? = null
    internal var togetherJob: Job? = null
    internal var aiJob: Job? = null
    internal var aiToken = 0L
    internal var barcodeJob: Job? = null
    internal var barcodeToken = 0L
    internal var aiPendingTurn: MealAiTurn? = null
    internal val favouritesInFlight = mutableSetOf<Long>()

    /** A basal reminder or an existing record hides the favourite chips, so it does not observe the list. */
    fun onOpened(showFavourites: Boolean = true) {
        session += 1
        stopSearch()
        stopAi()
        stopBarcode()
        store.updateMeal { MealFormUiState() }
        if (showFavourites) {
            observeFavourites()
            observeQuick()
        } else {
            stopFavourites()
            stopQuick()
        }
    }

    fun onComponentAdded(name: String) {
        if (!this.editable()) return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val key = nextKey++
        val draft = MealComponentDraft(
            key = key,
            nameText = trimmed,
            countText = environment.formatter.formatCount(INITIAL_GRAMS_COUNT),
            countExact = INITIAL_GRAMS_COUNT,
            unit = NaturalUnit.G,
            macroSource = MacroSource.MANUAL,
        ).withStartingBasis(environment.formatter)
        store.updateMeal {
            it.copy(
                components = it.components + draft,
                expandedKey = key,
                unitDialogFor = null,
                noComponentsError = false,
                saveErrorVisible = false,
            )
        }
    }

    fun onComponentExpanded(key: Long) = edit { meal ->
        if (meal.components.any { it.key == key }) meal.copy(expandedKey = key) else meal
    }

    fun onComponentCollapsed() = edit { it.copy(expandedKey = null) }

    fun onComponentRemoved(key: Long) = edit { meal ->
        if (meal.aiRowLocked(key)) return@edit meal
        meal.copy(
            components = meal.components.filterNot { it.key == key },
            expandedKey = meal.expandedKey?.takeUnless { it == key },
            errors = meal.errors - key,
            unitDialogFor = meal.unitDialogFor?.takeUnless { it == key },
            saveErrorVisible = false,
        ).withoutEndedAiDraft()
    }

    fun onUnitDialogOpened(key: Long) = edit { meal ->
        if (meal.components.any { it.key == key }) meal.copy(unitDialogFor = key) else meal
    }

    fun onUnitDialogDismissed() = edit { it.copy(unitDialogFor = null) }

    fun onUnitSelected(key: Long, code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        val targetUnit = NaturalUnit.fromCode(trimmed)
        this.edit { meal ->
            val draft = meal.components.firstOrNull { it.key == key } ?: return@edit meal
            if (meal.aiRowLocked(key)) return@edit meal
            val switched = switchUnit(draft, targetUnit, environment.formatter)
            val currentErrors = meal.errors[key]
            val clearedErrors = currentErrors?.let { errors ->
                errors.copy(overWeight = null).takeIf { it.hasErrors }
            }
            val nextErrors = when {
                currentErrors == null -> meal.errors
                clearedErrors == null -> meal.errors - key
                else -> meal.errors + (key to clearedErrors)
            }
            meal.copy(
                components = meal.components.map { if (it.key == key) switched else it },
                errors = nextErrors,
                unitDialogFor = null,
                saveErrorVisible = false,
            )
        }
    }

    fun onSaveClicked() {
        val composer = store.current()
        val meal = composer.meal
        if (!meal.saveBlocked() && !composer.isDeleting) {
            if (meal.components.isEmpty()) {
                if (meal.search.query.isBlank()) {
                    store.updateMeal {
                        it.copy(noComponentsError = true, errors = emptyMap(), saveErrorVisible = false)
                    }
                } else {
                    saveTitleOnly(composer)
                }
            } else {
                this.submit(composer)
            }
        }
    }

    internal fun edit(transform: (MealFormUiState) -> MealFormUiState) {
        if (this.editable()) store.updateMeal(transform)
    }

    private companion object {
        const val INITIAL_GRAMS_COUNT = 100.0
    }
}

internal fun switchUnit(
    original: MealComponentDraft,
    target: NaturalUnit,
    formatter: MealNumberFormatter,
): MealComponentDraft = if (original.unit == target) {
    original
} else {
    val draft = original.withBasis(false, formatter)
    val grams = draft.gramsPerUnit?.takeIf { it.isFinite() && it > 0.0 }
    val fromGrams = draft.unit == NaturalUnit.G
    val toGrams = target == NaturalUnit.G
    if (fromGrams == toGrams || grams == null) {
        draft.copy(unit = target, gramsPerUnit = null, gramsText = "", macroAnchor = null)
    } else {
        val countFactor = if (fromGrams) 1.0 / grams else grams
        val macroFactor = if (fromGrams) grams else 1.0 / grams
        if (!countFactor.isFinite() || !macroFactor.isFinite()) {
            draft.copy(unit = target, gramsPerUnit = null, gramsText = "", macroAnchor = null)
        } else {
            convertDraft(draft, target, countFactor, macroFactor, formatter)
        }
    }
}

private fun convertDraft(
    draft: MealComponentDraft,
    target: NaturalUnit,
    countFactor: Double,
    macroFactor: Double,
    formatter: MealNumberFormatter,
): MealComponentDraft {
    val count = draft.countValue()?.takeIf { it.isFinite() }?.let { it * countFactor }
    val carbs = draft.carbsValue()?.takeIf { it.isFinite() }?.let { it * macroFactor }
    val protein = draft.proteinValue()?.takeIf { it.isFinite() }?.let { it * macroFactor }
    val fat = draft.fatValue()?.takeIf { it.isFinite() }?.let { it * macroFactor }
    val converted = listOfNotNull(count, carbs, protein, fat)
    if (converted.any { !it.isFinite() }) {
        return draft.copy(unit = target, gramsPerUnit = null, gramsText = "", macroAnchor = null)
    }
    return draft.copy(
        unit = target,
        countText = count?.let { formatter.formatCount(it) } ?: draft.countText,
        countExact = count,
        carbsText = carbs?.let { formatter.formatMacro(it) } ?: draft.carbsText,
        carbsExact = carbs,
        proteinText = protein?.let { formatter.formatMacro(it) } ?: draft.proteinText,
        proteinExact = protein,
        fatText = fat?.let { formatter.formatMacro(it) } ?: draft.fatText,
        fatExact = fat,
    ).anchoredNow()
}

/** While an AI request runs its rows are read-only, so the result cannot overwrite an edit (UI spec 0003 section 9). */
internal fun MealFormUiState.aiRowLocked(key: Long): Boolean =
    ai.inFlight && components.any { it.key == key && it.macroSource == MacroSource.LLM }

internal fun ComposerStateStore.updateMeal(transform: (MealFormUiState) -> MealFormUiState) {
    update { it.copy(meal = transform(it.meal).withoutStalePickedName()) }
}

internal fun MealFormUiState.editComponent(
    key: Long,
    clearError: (MealComponentErrors) -> MealComponentErrors,
    preserveExact: Boolean = true,
    transform: (MealComponentDraft) -> MealComponentDraft,
): MealFormUiState {
    val current = components.firstOrNull { it.key == key }?.takeUnless { aiRowLocked(key) } ?: return this
    val next = transform(current)
    val updated = if (!preserveExact) next else next.copy(
        countExact = if (next.countText == current.countText) current.countExact else next.countExact,
        carbsExact = if (next.carbsText == current.carbsText) current.carbsExact else next.carbsExact,
        proteinExact = if (next.proteinText == current.proteinText) current.proteinExact else next.proteinExact,
        fatExact = if (next.fatText == current.fatText) current.fatExact else next.fatExact,
        sugarsExact = if (next.sugarsText == current.sugarsText) current.sugarsExact else next.sugarsExact,
    )
    val nextComponents = components.map { if (it.key == key) updated else it }
    val currentErrors = errors[key]
    val nextErrors = if (currentErrors == null) {
        errors
    } else {
        val cleared = clearError(currentErrors)
        if (cleared.hasErrors) errors + (key to cleared) else errors - key
    }
    return copy(components = nextComponents, errors = nextErrors, saveErrorVisible = false)
}
