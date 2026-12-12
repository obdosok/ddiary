package com.ddiary.llm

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
