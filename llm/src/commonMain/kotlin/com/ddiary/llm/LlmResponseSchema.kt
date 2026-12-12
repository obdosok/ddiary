package com.ddiary.llm

data class LlmResponseSchema(
    val name: String,
    val jsonSchema: String,
) {
    init {
        require(name.isNotBlank()) { "Response schema name must not be blank" }
        require(jsonSchema.isNotBlank()) { "Response schema jsonSchema must not be blank" }
    }
}
