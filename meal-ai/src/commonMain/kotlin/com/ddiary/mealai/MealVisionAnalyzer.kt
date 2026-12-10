package com.ddiary.mealai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/**
 * Domain service for multimodal meal analysis with strict Structured Output,
 * dosing-advice guardrails, allowlist read-only tools, and bounded validation retries
 * (see docs/specs/0002-meal-ai.md and docs/adr/0006-openai-compat-llm-adapter.md).
 */
class MealVisionAnalyzer(
    private val client: LlmClient,
    private val toolRegistry: MealToolRegistry = MealToolRegistry.forFoodDefaults(EmptyFoodDefaultsSource),
    private val maxTokens: Int = LlmRequest.DEFAULT_MAX_TOKENS,
    private val maxValidationRetries: Int = MAX_VALIDATION_RETRIES,
    private val maxToolRounds: Int = MAX_TOOL_ROUNDS,
) {
    init {
        require(maxTokens > 0) { "maxTokens must be positive" }
        require(maxValidationRetries >= 0) { "maxValidationRetries must be non-negative" }
        require(maxToolRounds >= 0) { "maxToolRounds must be non-negative" }
    }

    suspend fun analyze(input: MealAnalysisInput): MealAnalysisResult {
        var finalResult: MealAnalysisResult? = null
        analyzeStream(input).collect { event ->
            if (event is MealAnalysisEvent.Completed) {
                finalResult = event.result
            }
        }
        return requireNotNull(finalResult) { "MealVisionAnalyzer stream ended without Completed event" }
    }

    fun analyzeStream(input: MealAnalysisInput): Flow<MealAnalysisEvent> = flow {
        val messages = mutableListOf<LlmMessage>(
            LlmMessage.System(buildSystemPrompt(input.languageTag)),
            LlmMessage.User(text = input.text, photo = input.photo),
        )
        val telemetry = TelemetryAccumulator()
        var toolRounds = 0
        var validationFailures = 0

        while (true) {
            val request = LlmRequest(
                messages = messages.toList(),
                responseSchema = MealDraftValidator.responseSchema,
                tools = toolRegistry.definitions,
                maxTokens = maxTokens,
            )

            val response = when (val step = executeLlmTurn(request, telemetry)) {
                is TurnOutcome.Succeeded -> step.response
                is TurnOutcome.Failed -> {
                    emit(MealAnalysisEvent.Completed(MealAnalysisResult.Failure(step.error)))
                    return@flow
                }
            }

            when (response.finishReason) {
                LlmFinishReason.REFUSAL -> {
                    emit(MealAnalysisEvent.Completed(MealAnalysisResult.Failure(MealAiError.Refusal)))
                    return@flow
                }
                LlmFinishReason.LENGTH -> {
                    emit(MealAnalysisEvent.Completed(MealAnalysisResult.Failure(MealAiError.Truncated)))
                    return@flow
                }
                LlmFinishReason.TOOL_CALLS -> {
                    if (toolRounds >= maxToolRounds) {
                        val failure = MealAnalysisResult.Failure(MealAiError.ToolLoopLimitExceeded)
                        emit(MealAnalysisEvent.Completed(failure))
                        return@flow
                    }
                    toolRounds++
                    handleToolCalls(messages, response)
                }
                LlmFinishReason.STOP -> {
                    val done = handleStopResponse(messages, response, telemetry, validationFailures)
                    if (done != null) {
                        emit(MealAnalysisEvent.Completed(done))
                        return@flow
                    }
                    validationFailures++
                }
            }
        }
    }

    private suspend fun FlowCollector<MealAnalysisEvent>.executeLlmTurn(
        request: LlmRequest,
        telemetry: TelemetryAccumulator,
    ): TurnOutcome = try {
        var finalResponse: LlmResponse? = null
        client.stream(request).collect { event ->
            when (event) {
                is LlmStreamEvent.ToolStart ->
                    emit(MealAnalysisEvent.ToolStart(event.callId, event.toolName, event.argumentsJson))
                is LlmStreamEvent.ToolResult ->
                    emit(MealAnalysisEvent.ToolResult(event.callId, event.toolName, event.output, event.isError))
                is LlmStreamEvent.Delta ->
                    emit(MealAnalysisEvent.Delta(event.text))
                is LlmStreamEvent.Done ->
                    finalResponse = event.response
            }
        }
        val response = finalResponse
        if (response == null) {
            TurnOutcome.Failed(MealAiError.ContractViolation("LLM stream terminated without a Done event"))
        } else {
            telemetry.record(response)
            TurnOutcome.Succeeded(response)
        }
    } catch (e: LlmTransportException) {
        TurnOutcome.Failed(MealAiError.TransportFailure(e.statusCode, e.message ?: "Transport failure"))
    }

    private suspend fun FlowCollector<MealAnalysisEvent>.handleToolCalls(
        messages: MutableList<LlmMessage>,
        response: LlmResponse,
    ) {
        val assistantMsg = LlmMessage.Assistant(
            content = response.rawOutput.ifBlank { null },
            toolCalls = response.toolCalls,
        )
        messages.add(assistantMsg)
        for (call in response.toolCalls) {
            val result = toolRegistry.execute(call)
            emit(MealAnalysisEvent.ToolResult(call.id, call.name, result.output, result.isError))
            messages.add(LlmMessage.ToolResult(toolCallId = call.id, toolName = call.name, content = result.output))
        }
    }

    private fun handleStopResponse(
        messages: MutableList<LlmMessage>,
        response: LlmResponse,
        telemetry: TelemetryAccumulator,
        validationFailures: Int,
    ): MealAnalysisResult? = when (val outcome = MealDraftValidator.parseAndValidate(response.rawOutput)) {
        is DraftValidationOutcome.Valid ->
            MealAnalysisResult.Success(draft = outcome.draft, metadata = telemetry.snapshot())
        is DraftValidationOutcome.Invalid -> {
            if (validationFailures >= maxValidationRetries) {
                val error = if (outcome.isDosingAdvice) {
                    MealAiError.DosingAdviceRejected(outcome.reason)
                } else {
                    MealAiError.ContractViolation(outcome.reason)
                }
                MealAnalysisResult.Failure(error)
            } else {
                messages.add(LlmMessage.Assistant(content = response.rawOutput))
                messages.add(
                    LlmMessage.User(
                        text = "Your previous JSON response failed validation: ${outcome.reason}. " +
                            "Return ONLY valid JSON matching the schema with accurate non-negative macros " +
                            "(total macros <= total_grams when total_grams is set) and zero insulin or medical advice.",
                    ),
                )
                null
            }
        }
    }

    private sealed interface TurnOutcome {
        data class Succeeded(val response: LlmResponse) : TurnOutcome
        data class Failed(val error: MealAiError) : TurnOutcome
    }

    private class TelemetryAccumulator {
        private var model: String? = null
        private var latencyMs: Long = 0L
        private var inputTokens: Int? = null
        private var outputTokens: Int? = null

        fun record(response: LlmResponse) {
            if (response.model != null) model = response.model
            latencyMs += response.latencyMs
            val usage = response.usage
            if (usage != null) {
                inputTokens = (inputTokens ?: 0) + usage.inputTokens
                outputTokens = (outputTokens ?: 0) + usage.outputTokens
            }
        }

        fun snapshot(): MealAnalysisMetadata = MealAnalysisMetadata(
            model = model,
            latencyMs = latencyMs,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
        )
    }

    companion object {
        const val MAX_VALIDATION_RETRIES: Int = 2
        const val MAX_TOOL_ROUNDS: Int = 4

        internal fun buildSystemPrompt(languageTag: String): String {
            val normalized = languageTag.trim().lowercase()
            val targetLanguage = if (
                normalized == "ru" || normalized.startsWith("ru-") || normalized.startsWith("ru_")
            ) {
                "Russian"
            } else {
                "English"
            }
            return "You are a nutrition estimation assistant for a personal food diary. " +
                "Write dish_name, component name, and notes in $targetLanguage. " +
                "Keep JSON keys, numbers, and natural_unit as canonical English enum codes " +
                "(g, ml, tsp, tbsp, cup, piece, slice, bowl). " +
                "Estimate only food composition and macronutrients (carbs, protein, fat in grams per unit). " +
                "For a single mixed dish, return one component; for a composite meal, list each component. " +
                "When total_grams is set, unit_count * (carbs + protein + fat) must not exceed total_grams. " +
                "Keep notes to a short statement of estimation assumptions (max 200 characters). " +
                "Never suggest insulin doses, bolus calculations, or medical advice. " +
                "Output strictly valid JSON matching the provided schema."
        }
    }
}
