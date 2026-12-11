package com.ddiary.llm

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
