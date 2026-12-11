package com.ddiary.llm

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
