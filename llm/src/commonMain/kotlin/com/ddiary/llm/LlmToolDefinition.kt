package com.ddiary.llm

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
