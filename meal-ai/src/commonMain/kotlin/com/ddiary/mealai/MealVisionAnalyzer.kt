package com.ddiary.mealai

import com.ddiary.domain.meal.EmptyFoodDefaultsSource
import com.ddiary.llm.LlmClient
import com.ddiary.llm.LlmFinishReason
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponse
import com.ddiary.llm.LlmStreamEvent
import com.ddiary.llm.LlmTransportException
import com.ddiary.llm.UntrustedText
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
    private val maxCallBudget: Int = MAX_CALL_BUDGET,
) {
    init {
        require(maxTokens > 0) { "maxTokens must be positive" }
        require(maxValidationRetries >= 0) { "maxValidationRetries must be non-negative" }
        require(maxToolRounds >= 0) { "maxToolRounds must be non-negative" }
        require(maxCallBudget > 0) { "maxCallBudget must be positive" }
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
        val messages = initialMessages(input)
        val telemetry = TelemetryAccumulator()
        var toolRounds = 0
        var validationFailures = 0
        var attemptsUsed = 0

        while (true) {
            val remainingBudget = maxCallBudget - attemptsUsed
            if (remainingBudget <= 0) {
                emit(MealAnalysisEvent.Completed(MealAnalysisResult.Failure(MealAiError.CallBudgetExceeded)))
                return@flow
            }
            val request = buildTurnRequest(messages, remainingBudget, input.mode)

            val response = when (val step = executeLlmTurn(request, telemetry, remainingBudget)) {
                is TurnOutcome.Succeeded -> {
                    attemptsUsed += step.response.attempts
                    step.response
                }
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
                    val stop = handleStopResponse(messages, response, telemetry, validationFailures, input.mode)
                    when (stop) {
                        is StopOutcome.Done -> {
                            emit(MealAnalysisEvent.Completed(stop.result))
                            return@flow
                        }
                        is StopOutcome.Retry -> {
                            validationFailures++
                            emit(MealAnalysisEvent.ValidationRetry(validationFailures, stop.reason))
                        }
                    }
                }
            }
        }
    }

    private fun initialMessages(input: MealAnalysisInput): MutableList<LlmMessage> = mutableListOf(
        LlmMessage.System(MealPrompts.buildSystemPrompt(input.languageTag, input.mode, input.isRefinement)),
        LlmMessage.User(text = MealPrompts.buildUserText(input), photos = input.photos),
    )

    private fun buildTurnRequest(
        messages: List<LlmMessage>,
        remainingBudget: Int,
        mode: MealAnalysisMode,
    ): LlmRequest =
        LlmRequest(
            messages = messages.toList(),
            responseSchema = MealDraftValidator.responseSchema,
            tools = if (mode == MealAnalysisMode.LABEL) emptyList() else toolRegistry.definitions,
            maxTokens = maxTokens,
            maxAttempts = remainingBudget,
        )

    private suspend fun FlowCollector<MealAnalysisEvent>.executeLlmTurn(
        request: LlmRequest,
        telemetry: TelemetryAccumulator,
        remainingBudget: Int,
    ): TurnOutcome = try {
        var finalResponse: LlmResponse? = null
        client.stream(request).collect { event ->
            when (event) {
                is LlmStreamEvent.ToolStart ->
                    emit(MealAnalysisEvent.ToolStart(event.callId, event.toolName, event.argumentsJson))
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
        val error = if (e.attempts >= remainingBudget) {
            MealAiError.CallBudgetExceeded
        } else {
            MealAiError.TransportFailure(e.statusCode, e.message ?: "Transport failure")
        }
        TurnOutcome.Failed(error)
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
            messages.add(
                LlmMessage.ToolResult(
                    toolCallId = call.id,
                    toolName = call.name,
                    content = UntrustedText.wrap(result.output),
                ),
            )
        }
    }

    private fun handleStopResponse(
        messages: MutableList<LlmMessage>,
        response: LlmResponse,
        telemetry: TelemetryAccumulator,
        validationFailures: Int,
        mode: MealAnalysisMode,
    ): StopOutcome = when (val outcome = MealDraftValidator.parseAndValidate(response.rawOutput, mode)) {
        is DraftValidationOutcome.Valid ->
            StopOutcome.Done(
                MealAnalysisResult.Success(outcome.draft, outcome.confidence, telemetry.snapshot()),
            )
        is DraftValidationOutcome.Invalid -> {
            if (validationFailures >= maxValidationRetries) {
                val error = if (outcome.isDosingAdvice) {
                    MealAiError.DosingAdviceRejected(outcome.reason)
                } else {
                    MealAiError.ContractViolation(outcome.reason)
                }
                StopOutcome.Done(MealAnalysisResult.Failure(error))
            } else {
                messages.add(LlmMessage.Assistant(content = response.rawOutput))
                messages.add(
                    LlmMessage.User(
                        text = "Your previous JSON response failed validation: ${outcome.reason}. " +
                            "Return ONLY valid JSON matching the schema with accurate non-negative macros " +
                            "(total macros <= total_grams when total_grams is set) and zero insulin or medical advice.",
                    ),
                )
                StopOutcome.Retry(outcome.reason)
            }
        }
    }

    private sealed interface StopOutcome {
        data class Done(val result: MealAnalysisResult) : StopOutcome
        data class Retry(val reason: String) : StopOutcome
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
        const val MAX_CALL_BUDGET: Int = 8
    }
}
