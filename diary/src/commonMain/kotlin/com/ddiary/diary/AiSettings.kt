package com.ddiary.diary

/**
 * The user's AI provider choice and consent (docs/specs/0003-core-data.md item 8). Every value is
 * `null` until set; the API key is never part of it (it lives in platform secure storage).
 */
data class AiSettings(
    val provider: String? = null,
    val baseUrl: String? = null,
    val model: String? = null,
    val consentHost: String? = null,
    val consentAtMs: Long? = null,
)
