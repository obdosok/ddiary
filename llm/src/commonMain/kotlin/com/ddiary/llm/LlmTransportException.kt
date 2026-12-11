package com.ddiary.llm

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
