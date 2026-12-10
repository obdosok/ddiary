package com.ddiary.mealai

/** Transport-layer image payload for multimodal LLM requests (see docs/adr/0001-architecture-and-ai-boundary.md). */
class LlmImage(
    val bytes: ByteArray,
    val mimeType: String,
) {
    init {
        require(bytes.isNotEmpty()) { "Image bytes must not be empty" }
        require(mimeType.isNotBlank()) { "Image mimeType must not be blank" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LlmImage) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + mimeType.hashCode()

    override fun toString(): String = "LlmImage(size=${bytes.size}, mimeType=$mimeType)"
}

data class LlmRequest(
    val text: String,
    val jsonSchema: String,
    val photo: LlmImage? = null,
) {
    init {
        require(text.isNotBlank() || photo != null) {
            "LlmRequest must include non-blank text or a photo"
        }
        require(jsonSchema.isNotBlank()) {
            "LlmRequest jsonSchema must not be blank"
        }
    }
}

data class LlmResponse(
    val rawOutput: String,
)

/** Transport-only LLM port; provider adapters live outside the core domain (see docs/specs/0002-meal-ai.md). */
interface LlmClient {
    suspend fun complete(request: LlmRequest): LlmResponse
}
