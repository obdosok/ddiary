package com.ddiary.llm

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Transport-layer image payload for multimodal LLM requests (see docs/specs/0002-meal-ai.md). */
class LlmImage(
    val bytes: ByteArray,
    val mimeType: String,
) {
    init {
        require(bytes.isNotEmpty()) { "Image bytes must not be empty" }
        require(bytes.size <= MAX_BYTES) {
            "Image size (${bytes.size} bytes) exceeds maximum allowed size of $MAX_BYTES bytes"
        }
        require(mimeType.isNotBlank()) { "Image mimeType must not be blank" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LlmImage) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = HASH_MULTIPLIER * bytes.contentHashCode() + mimeType.hashCode()

    override fun toString(): String = "LlmImage(size=${bytes.size}, mimeType=$mimeType)"

    companion object {
        /**
         * 3.5 MiB raw image limit so base64-encoded payloads (~4.67 MiB) stay below the smallest
         * 5 MB provider ceiling across Anthropic and OpenAI (see docs/specs/0002-meal-ai.md).
         */
        const val MAX_BYTES: Int = 3_670_016
        private const val HASH_MULTIPLIER: Int = 31
    }
}

sealed interface LlmMessage {
    data class System(val content: String) : LlmMessage {
        init {
            require(content.isNotBlank()) { "System message content must not be blank" }
        }
    }

    data class User(
        val text: String? = null,
        val photo: LlmImage? = null,
    ) : LlmMessage {
        init {
            require(!text.isNullOrBlank() || photo != null) {
                "User message must include non-blank text or a photo"
            }
        }
    }

    data class Assistant(
        val content: String? = null,
        val toolCalls: List<LlmToolCall> = emptyList(),
    ) : LlmMessage

    data class ToolResult(
        val toolCallId: String,
        val toolName: String,
        val content: String,
    ) : LlmMessage {
        init {
            require(toolCallId.isNotBlank()) { "ToolResult toolCallId must not be blank" }
            require(toolName.isNotBlank()) { "ToolResult toolName must not be blank" }
        }
    }
}

data class LlmToolDefinition(
    val name: String,
    val description: String,
    val parametersJsonSchema: String,
) {
    init {
        require(name.isNotBlank()) { "Tool name must not be blank" }
        require(description.isNotBlank()) { "Tool description must not be blank" }
        require(parametersJsonSchema.isNotBlank()) { "Tool parametersJsonSchema must not be blank" }
    }
}

data class LlmToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
) {
    init {
        require(id.isNotBlank()) { "Tool call id must not be blank" }
        require(name.isNotBlank()) { "Tool call name must not be blank" }
    }
}

data class LlmResponseSchema(
    val name: String,
    val jsonSchema: String,
) {
    init {
        require(name.isNotBlank()) { "Response schema name must not be blank" }
        require(jsonSchema.isNotBlank()) { "Response schema jsonSchema must not be blank" }
    }
}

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
