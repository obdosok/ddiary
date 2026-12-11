package com.ddiary.llm

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

enum class LlmFinishReason {
    STOP,
    LENGTH,
    TOOL_CALLS,
    REFUSAL,
}

data class LlmUsage(
    val inputTokens: Int,
    val outputTokens: Int,
) {
    init {
        require(inputTokens >= 0) { "inputTokens must be non-negative" }
        require(outputTokens >= 0) { "outputTokens must be non-negative" }
    }
}

data class LlmRequest(
    val messages: List<LlmMessage>,
    val responseSchema: LlmResponseSchema,
    val tools: List<LlmToolDefinition> = emptyList(),
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
    val maxAttempts: Int? = null,
) {
    init {
        require(messages.isNotEmpty()) { "LlmRequest must include at least one message" }
        require(maxTokens > 0) { "LlmRequest maxTokens must be positive, got $maxTokens" }
        require(maxAttempts == null || maxAttempts > 0) {
            "LlmRequest maxAttempts must be positive when set, got $maxAttempts"
        }
    }

    companion object {
        /**
         * Default max_tokens accommodates Claude 5 thinking tokens counted toward max_tokens
         * on the OpenAI-compatible endpoint (see docs/adr/0006-openai-compat-llm-adapter.md).
         */
        const val DEFAULT_MAX_TOKENS: Int = 4096
    }
}

data class LlmResponse(
    val rawOutput: String,
    val finishReason: LlmFinishReason = LlmFinishReason.STOP,
    val toolCalls: List<LlmToolCall> = emptyList(),
    val usage: LlmUsage? = null,
    val model: String? = null,
    val latencyMs: Long = 0L,
    val attempts: Int = 1,
) {
    init {
        require(attempts >= 1) { "LlmResponse attempts must be at least 1, got $attempts" }
    }
}

sealed interface LlmStreamEvent {
    data class ToolStart(
        val callId: String,
        val toolName: String,
        val argumentsJson: String,
    ) : LlmStreamEvent

    data class ToolResult(
        val callId: String,
        val toolName: String,
        val output: String,
        val isError: Boolean,
    ) : LlmStreamEvent

    data class Delta(val text: String) : LlmStreamEvent

    data class Done(val response: LlmResponse) : LlmStreamEvent
}

/** Transport-level exception thrown by `LlmClient` adapters without leaking secrets or health data. */
class LlmTransportException(
    val statusCode: Int?,
    message: String,
    cause: Throwable? = null,
    val attempts: Int = 1,
) : Exception(message, cause) {
    init {
        require(attempts >= 1) { "LlmTransportException attempts must be at least 1, got $attempts" }
    }
}

/**
 * Transport-only LLM port; provider adapters live outside `:llm`
 * (see docs/adr/0007-layered-adapters-and-per-entity-entry-services.md).
 */
interface LlmClient {
    suspend fun complete(request: LlmRequest): LlmResponse

    fun stream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val response = complete(request)
        if (response.rawOutput.isNotEmpty()) {
            emit(LlmStreamEvent.Delta(response.rawOutput))
        }
        emit(LlmStreamEvent.Done(response))
    }
}
