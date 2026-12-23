package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MacroSource

/** AI draft state of the meal form (UI spec 0003 section 9); every field is empty until a parse runs. */
data class MealAiState(
    val inFlight: Boolean = false,
    /** The in-flight turn is a refinement, so the rows stay and only the line shows the wait. */
    val refining: Boolean = false,
    val gate: MealAiGate? = null,
    val error: MealAiFormError? = null,
    val providerName: String = "",
    /** The model name the failed request used, shown only in the model error message. */
    val model: String = "",
    /** The typed text the draft answers; refinements send it again with the current draft. */
    val sourceText: String = "",
    /** Draft versions, oldest first; the last one is current. */
    val versions: List<MealAiVersion> = emptyList(),
    val refinementsSent: Int = 0,
    val refineText: String = "",
    val changedKeys: Set<Long> = emptySet(),
    /** The meal's carbs before the last refinement, as the exact value; the card shows it as "was ~N". */
    val carbsBefore: Double? = null,
) {
    val current: MealAiVersion? get() = versions.lastOrNull()
    val canUndo: Boolean get() = versions.size > 1
    val canRefine: Boolean get() = refinementsSent < MAX_REFINEMENTS

    /** Whether a refinement turn with [clarification] may go out now. */
    fun canSend(clarification: String, hasPhotos: Boolean = false): Boolean =
        canRefine && !inFlight && clarification.isNotEmpty() && (!hasDraft || sourceText.isNotBlank() || hasPhotos)

    /** A request has answered; until then a turn sends the meal as it stands in the form. */
    val hasDraft: Boolean get() = current?.isSavedRows == false

    companion object {
        const val MAX_REFINEMENTS: Int = 3
    }
}

/** With its last AI row gone a draft is over: a later AI row must not be sent with the old text (T10.90). */
internal fun MealFormUiState.withoutEndedAiDraft(): MealFormUiState =
    if (hasAiComponent || ai.versions.isEmpty()) {
        this
    } else {
        copy(
            ai = ai.copy(
                sourceText = "",
                versions = emptyList(),
                refinementsSent = 0,
                refineText = "",
                changedKeys = emptySet(),
                carbsBefore = null,
            ),
        )
    }

/** Any AI-sourced component marks the meal as an estimate (summary "~"); AI rows only, never label rows. */
val MealFormUiState.hasAiComponent: Boolean
    get() = components.any { it.macroSource == MacroSource.LLM }

/** Save reads "Checked, save" while an AI or label-photo value is in the meal (UI spec 0003, D193). */
val MealFormUiState.hasCheckedValue: Boolean
    get() = components.any { it.macroSource == MacroSource.LLM || it.macroSource == MacroSource.LABEL }
