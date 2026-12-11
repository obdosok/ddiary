package com.ddiary.llm.openaicompat

import com.ddiary.common.ApiKey

/**
 * Configuration for [OpenAiCompatLlmClient] (see docs/adr/0006-openai-compat-llm-adapter.md).
 * Works across OpenAI, Anthropic's OpenAI-compatible endpoint, Gemini OpenAI-compat, and local Ollama.
 */
data class OpenAiCompatConfig(
    val baseUrl: String,
    val model: String,
    val apiKey: ApiKey? = null,
    val connectTimeoutMs: Long = DEFAULT_CONNECT_TIMEOUT_MS,
    val requestTimeoutMs: Long = DEFAULT_REQUEST_TIMEOUT_MS,
    val maxRetries: Int = DEFAULT_MAX_RETRIES,
    val initialRetryDelayMs: Long = DEFAULT_INITIAL_RETRY_DELAY_MS,
) {
    val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    init {
        require(normalizedBaseUrl.isNotBlank()) { "baseUrl must not be blank" }
        require(model.isNotBlank()) { "model must not be blank" }
        require(connectTimeoutMs > 0L) { "connectTimeoutMs must be positive" }
        require(requestTimeoutMs > 0L) { "requestTimeoutMs must be positive" }
        require(maxRetries >= 0) { "maxRetries must be non-negative" }
        require(initialRetryDelayMs >= 0L) { "initialRetryDelayMs must be non-negative" }
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 15_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 60_000L
        const val DEFAULT_MAX_RETRIES: Int = 3
        const val DEFAULT_INITIAL_RETRY_DELAY_MS: Long = 500L
    }
}
