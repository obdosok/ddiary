package com.ddiary.llm

data class LlmUsage(
    val inputTokens: Int,
    val outputTokens: Int,
) {
    init {
        require(inputTokens >= 0) { "inputTokens must be non-negative" }
        require(outputTokens >= 0) { "outputTokens must be non-negative" }
    }
}
