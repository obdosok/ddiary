package com.ddiary.diary

import com.ddiary.common.ApiKey

/** What an app needs to build its OpenAI-compatible client (ADR 0006); the key never prints itself. */
data class AiClientConfig(val baseUrl: String, val model: String, val apiKey: ApiKey)

/** The client config when a known provider, an https URL, a model and a key are all saved; otherwise null. */
fun aiClientConfigOrNull(settings: AiSettings, key: ApiKey?): AiClientConfig? {
    val baseUrl = settings.baseUrl?.takeIf { aiHostOf(it) != null }
    val model = settings.model?.takeIf { it.isNotBlank() }
    val known = AiProvider.fromCode(settings.provider) != null
    return if (known && key != null) baseUrl?.let { url -> model?.let { AiClientConfig(url, it, key) } } else null
}
