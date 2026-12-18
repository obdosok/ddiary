package com.ddiary.app.store

import com.ddiary.common.ApiKey
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.AiClientConfig
import com.ddiary.diary.AiProvider
import com.ddiary.diary.AiSettings
import com.ddiary.diary.aiAvailability
import com.ddiary.diary.aiClientConfigOrNull
import com.ddiary.diary.aiHostOf
import com.ddiary.llm.openaicompat.OpenAiCompatLlmClient

/** A provider client with the host and model its requests are cached under and the name error messages use. */
internal class AiClientSetup(
    val client: OpenAiCompatLlmClient,
    val host: String,
    val model: String,
    val providerName: String,
)

/**
 * The client for the one [saved] settings snapshot, or null unless that same snapshot is set up and consented to
 * exactly its own host (spec 7.4, threat model: consent per host). Availability and the client come from one read,
 * so a provider or URL changed after the form's consent check can never send a request to an unconsented host.
 */
internal fun consentedClientSetup(
    saved: AiSettings,
    key: ApiKey?,
    build: (AiClientConfig) -> OpenAiCompatLlmClient,
): AiClientSetup? {
    val config = aiClientConfigOrNull(saved, key)
    val host = aiHostOf(saved.baseUrl)
    val provider = AiProvider.fromCode(saved.provider)
    if (aiAvailability(saved, keySaved = true) != AiAvailability.Ready) return null
    return if (config != null && host != null && provider != null) {
        AiClientSetup(build(config), host, config.model, provider.displayName(host))
    } else {
        null
    }
}
