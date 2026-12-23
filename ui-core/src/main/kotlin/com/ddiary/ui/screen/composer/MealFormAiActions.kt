package com.ddiary.ui.screen.composer

import com.ddiary.diary.mealTextOrAuto
import com.ddiary.domain.meal.MacroSource
import com.ddiary.mealai.MealAnalysisInput

/** The parse row is offered only where the app wired the AI collaborators. */
internal val MealFormController.aiWired: Boolean get() = environment.ai != null

/**
 * "Parse with AI": sends the field text and the meal photos in one request; a second tap while a request runs is
 * ignored (D68).
 */
fun MealFormController.onParseWithAi() {
    val meal = store.current().meal
    val text = meal.search.query.trim()
    if (meal.saveBlocked() || (text.isEmpty() && meal.photos.isEmpty())) return
    startAi(MealAiTurn(text = text, photos = meal.photos), agreedHost = null)
}

fun MealFormController.onRefineTextChanged(text: String) = edit {
    it.copy(ai = it.ai.copy(refineText = text.take(MealAnalysisInput.MAX_CLARIFICATION_LENGTH)))
}

/** Sends the refine line with the current AI rows only (T05.12); at most [MealAiState.MAX_REFINEMENTS] turns. */
fun MealFormController.onRefineSent() {
    val meal = store.current().meal
    val rows = meal.components.filter { it.macroSource == MacroSource.LLM }
    val clarification = meal.ai.refineText.trim()
    if (rows.isEmpty() || !meal.ai.canSend(clarification, meal.photos.isNotEmpty()) || meal.isSaving) return
    val invalid = rows.firstOrNull { it.validationErrors().hasErrors }
    if (invalid != null) {
        val errors = rows.associate { it.key to it.validationErrors() }.filterValues { it.hasErrors }
        store.updateMeal { it.copy(errors = errors, expandedKey = invalid.key) }
    } else {
        val text = if (meal.ai.hasDraft) meal.ai.sourceText else meal.refinedName(rows)
        store.updateMeal { it.copy(ai = it.ai.copy(sourceText = text)) }
        startAi(MealAiTurn(text, meal.photos, rows, clarification), agreedHost = null)
    }
}

/** The meal name a first turn sends; an automatic one names the AI rows only, as other rows are never sent. */
private fun MealFormUiState.refinedName(rows: List<MealComponentDraft>): String =
    mealTextOrAuto(description, rows.map { it.nameText.trim() }).take(MealAnalysisInput.MAX_TEXT_LENGTH)

/** Back one draft version; the sent-turn count is not refunded, so the call budget stays bounded. */
fun MealFormController.onRefineUndone() = edit { meal ->
    val ai = meal.ai
    val previous = ai.versions.getOrNull(ai.versions.size - 2)
    if (ai.inFlight || previous == null || meal.isSaving) {
        meal
    } else {
        meal.copy(
            components = meal.components.replacingAi(previous.drafts),
            ai = ai.copy(versions = ai.versions.dropLast(1), changedKeys = emptySet(), carbsBefore = null),
            saveErrorVisible = false,
        )
    }
}

/** Cancel parsing: the call stops and a late result is dropped; every form value stays. */
fun MealFormController.onParseCancelled() {
    stopAi()
    store.updateMeal { it.copy(ai = it.ai.copy(inFlight = false, refining = false)) }
}

fun MealFormController.onAiGateDismissed() {
    aiPendingTurn = null
    store.updateMeal { it.copy(ai = it.ai.copy(gate = null)) }
}

/** Agree stores the consent for the named host, then runs the request that raised the dialog. */
fun MealFormController.onAiConsentAgreed() {
    val gate = store.current().meal.ai.gate as? MealAiGate.Consent ?: return
    val turn = aiPendingTurn ?: return
    startAi(turn, agreedHost = gate.host)
}

fun MealFormController.onAiErrorDismissed() = edit { it.copy(ai = it.ai.copy(error = null)) }

/** Called when the sheet closes or the form reopens: the request stops and its late result is dropped. */
internal fun MealFormController.stopAi() {
    aiJob?.cancel()
    aiJob = null
    aiToken += 1
    aiPendingTurn = null
}
