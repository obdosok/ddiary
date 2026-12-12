package com.ddiary.llm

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
