package com.ddiary.llm

sealed interface LlmMessage {
    data class System(val content: String) : LlmMessage {
        init {
            require(content.isNotBlank()) { "System message content must not be blank" }
        }
    }

    data class User(
        val text: String? = null,
        val photos: List<LlmImage> = emptyList(),
    ) : LlmMessage {
        init {
            require(!text.isNullOrBlank() || photos.isNotEmpty()) {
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
