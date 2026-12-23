package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MacroSource
import com.ddiary.mealai.MealConfidence
import com.ddiary.mealai.MealAiError
import com.ddiary.mealai.MealAnalysisInput
import com.ddiary.mealai.MealAnalysisResult
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val MEAL_AI_SAVE_MARK_FAILED = LogEventCode("ui.meal_ai_mark_saved_failed")

private const val UNAUTHORIZED = 401
private const val FORBIDDEN = 403
private const val PAYMENT_REQUIRED = 402
private const val NOT_FOUND = 404
private const val REQUEST_TIMEOUT = 408
private const val TOO_MANY_REQUESTS = 429
private const val FIRST_SERVER_ERROR = 500
private const val LAST_SERVER_ERROR = 599

private sealed interface MealAiStep {
    data class Gated(val gate: MealAiGate) : MealAiStep

    data class Answered(val response: MealAiResponse) : MealAiStep

    /** A meal photo could not be read back from the store, so nothing was sent. */
    data object PhotoUnreadable : MealAiStep
}

/** After a meal with AI rows is saved, its cached request is linked to the meal; a failure is logged once. */
internal suspend fun MealFormController.markAiRequestSaved(meal: MealFormUiState, mealId: String) {
    val support = environment.ai
    val hash = meal.ai.current?.requestHash // null for the rows a saved meal opened with
    if (support == null || hash == null || !meal.hasAiComponent) return
    val failure = runCatching { support.analysis.markSaved(hash, mealId) }.exceptionOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    failure?.let { logAiFailure(MEAL_AI_SAVE_MARK_FAILED, it) }
}

internal fun MealFormController.startAi(turn: MealAiTurn, agreedHost: String?) {
    val support = environment.ai ?: return
    if (turn.text.length > MealAnalysisInput.MAX_TEXT_LENGTH) {
        store.updateMeal { it.copy(ai = it.ai.copy(error = MealAiFormError.FAILED)) }
        return
    }
    aiJob?.cancel()
    val token = ++aiToken
    val startSession = session
    aiPendingTurn = turn
    store.updateMeal {
        it.copy(ai = it.ai.copy(inFlight = true, refining = turn.isRefinement, gate = null, error = null))
    }
    aiJob = environment.scope.launch {
        val outcome = runCatching { askAi(support, environment, turn, agreedHost) }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let { logAiFailure(MEAL_AI_FAILED, it) }
        if (token == aiToken && startSession == session) {
            val step = outcome.getOrNull()
            step.failureOrNull()?.let { logAiResultFailure(it) }
            aiPendingTurn = turn.takeIf { step is MealAiStep.Gated }
            val newKeys = List(step.componentCount()) { nextKey++ }
            store.updateMeal { meal -> meal.withAiStep(step, turn, newKeys, environment.formatter) }
        }
    }
}

private suspend fun askAi(
    support: MealAiSupport,
    environment: MealFormEnvironment,
    turn: MealAiTurn,
    agreedHost: String?,
): MealAiStep {
    if (agreedHost != null) support.access.agreeToConsent(agreedHost)
    val gate = when (val availability = support.access.availability.first()) {
        AiAvailability.NotSetUp -> MealAiGate.SetUp
        is AiAvailability.NeedsConsent -> MealAiGate.Consent(availability.providerName, availability.host)
        AiAvailability.Ready -> null
    }
    return if (gate != null) {
        MealAiStep.Gated(gate)
    } else {
        val input = analysisInput(environment, turn)
        if (input == null) MealAiStep.PhotoUnreadable else MealAiStep.Answered(support.analysis.analyze(input))
    }
}

private fun MealAiStep?.failureOrNull(): MealAiError? =
    (((this as? MealAiStep.Answered)?.response as? MealAiResponse.Done)?.result as? MealAnalysisResult.Failure)?.error

private fun MealAiStep?.componentCount(): Int =
    (((this as? MealAiStep.Answered)?.response as? MealAiResponse.Done)?.result as? MealAnalysisResult.Success)
        ?.draft?.components?.size ?: 0

private fun MealFormUiState.withAiStep(
    step: MealAiStep?,
    turn: MealAiTurn,
    newKeys: List<Long>,
    formatter: MealNumberFormatter,
): MealFormUiState {
    val idle = ai.copy(inFlight = false, refining = false)
    val response = (step as? MealAiStep.Answered)?.response
    val done = response as? MealAiResponse.Done
    val success = done?.result as? MealAnalysisResult.Success
    val failure = done?.result as? MealAnalysisResult.Failure
    return when {
        step is MealAiStep.Gated -> copy(ai = idle.copy(gate = step.gate))
        step is MealAiStep.PhotoUnreadable -> copy(ai = idle.copy(error = MealAiFormError.PHOTO))
        response is MealAiResponse.NotReady -> copy(ai = idle.copy(gate = MealAiGate.SetUp))
        done != null && success != null && turn.label != null -> withLabel(success, done, newKeys, formatter)
        done != null && success != null -> withDraft(success, done, turn, newKeys, formatter)
        done != null && failure != null ->
            copy(
                ai = idle.copy(
                    error = failure.error.toFormError(),
                    providerName = done.providerName,
                    model = done.model,
                ),
            )
        else -> copy(ai = idle.copy(error = MealAiFormError.FAILED))
    }
}

private fun MealFormUiState.withDraft(
    result: MealAnalysisResult.Success,
    done: MealAiResponse.Done,
    turn: MealAiTurn,
    newKeys: List<Long>,
    formatter: MealNumberFormatter,
): MealFormUiState {
    val sent = turn.previousDrafts.orEmpty()
    val changed = mutableSetOf<Long>()
    val unused = components.filter { it.macroSource == MacroSource.LLM }.toMutableList()
    val drafts = result.draft.components.mapIndexed { index, component ->
        val match = unused.firstOrNull { it.nameText.trim().equals(component.name, ignoreCase = true) }
        if (match != null) unused.remove(match)
        when {
            match == null -> component.toDraft(newKeys[index], formatter).also {
                if (turn.isRefinement) changed += it.key
            }
            match.toMealComponentOrNull() == component -> match
            else -> component.toDraft(match.key, formatter).also { changed += it.key }
        }
    }
    val version = MealAiVersion(drafts, result.confidence, result.draft.notes, turn.clarification, done.requestHash)
    // Rows from a saved or picked meal have no version yet: "Undo" goes back to them as they were sent.
    val before = ai.current ?: MealAiVersion(sent, MealConfidence.MEDIUM, notes = "", turn = null, requestHash = null)
    val versions = if (turn.isRefinement) {
        ai.versions.dropLast(1) + before.copy(drafts = sent) + version
    } else {
        listOf(version)
    }
    return copy(
        // A first turn on saved or picked rows keeps an automatic name automatic.
        description = if (turn.isRefinement && !ai.hasDraft) {
            description
        } else {
            retypedTitleOrDescription().ifBlank { turn.text.ifBlank { result.draft.name.orEmpty() } }
        },
        components = components.replacingAi(drafts),
        expandedKey = null,
        errors = emptyMap(),
        noComponentsError = false,
        saveErrorVisible = false,
        search = MealSearchState(),
        ai = ai.copy(
            inFlight = false,
            refining = false,
            providerName = done.providerName,
            sourceText = turn.text,
            versions = versions,
            refinementsSent = if (turn.isRefinement) ai.refinementsSent + 1 else 0,
            refineText = "",
            changedKeys = changed,
            carbsBefore = if (turn.isRefinement) totalMacros.carbsGrams else null,
        ),
    )
}

/** The AI rows replace the earlier AI rows in place and every other row stays (UI spec 0003 section 9). */
internal fun List<MealComponentDraft>.replacingAi(drafts: List<MealComponentDraft>): List<MealComponentDraft> {
    val at = indexOfFirst { it.macroSource == MacroSource.LLM }.takeIf { it >= 0 } ?: size
    val others = filterNot { it.macroSource == MacroSource.LLM }
    return others.take(at) + drafts + others.drop(at)
}

private fun MealAiError.toFormError(): MealAiFormError = when (this) {
    is MealAiError.TransportFailure -> when (statusCode) {
        UNAUTHORIZED, FORBIDDEN -> MealAiFormError.KEY
        NOT_FOUND -> MealAiFormError.MODEL
        PAYMENT_REQUIRED, TOO_MANY_REQUESTS -> MealAiFormError.LIMIT
        null, REQUEST_TIMEOUT, in FIRST_SERVER_ERROR..LAST_SERVER_ERROR -> MealAiFormError.OFFLINE
        else -> MealAiFormError.FAILED
    }
    else -> MealAiFormError.FAILED
}

private fun MealFormController.logAiFailure(code: LogEventCode, failure: Throwable) {
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = code,
        traceId = TraceId(environment.idGenerator.nextId()),
        failure = failure,
    )
}
