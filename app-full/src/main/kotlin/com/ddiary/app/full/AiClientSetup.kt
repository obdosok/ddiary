package com.ddiary.app.full

import com.ddiary.llm.openaicompat.OpenAiCompatLlmClient

/** A provider client with the host and model its requests are cached under and the name error messages use. */
internal class AiClientSetup(
    val client: OpenAiCompatLlmClient,
    val host: String,
    val model: String,
    val providerName: String,
)
