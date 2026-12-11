package com.ddiary.llm

/** Transport-layer image payload for multimodal LLM requests (see docs/specs/0002-meal-ai.md). */
class LlmImage(
    val bytes: ByteArray,
    val mimeType: String,
) {
    init {
        require(bytes.isNotEmpty()) { "Image bytes must not be empty" }
        require(bytes.size <= MAX_BYTES) {
            "Image size (${bytes.size} bytes) exceeds maximum allowed size of $MAX_BYTES bytes"
        }
        require(mimeType.isNotBlank()) { "Image mimeType must not be blank" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LlmImage) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = HASH_MULTIPLIER * bytes.contentHashCode() + mimeType.hashCode()

    override fun toString(): String = "LlmImage(size=${bytes.size}, mimeType=$mimeType)"

    companion object {
        /**
         * 3.5 MiB raw image limit so base64-encoded payloads (~4.67 MiB) stay below the smallest
         * 5 MB provider ceiling across Anthropic and OpenAI (see docs/specs/0002-meal-ai.md).
         */
        const val MAX_BYTES: Int = 3_670_016
        private const val HASH_MULTIPLIER: Int = 31
    }
}
