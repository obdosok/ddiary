package com.ddiary.diary

import com.ddiary.common.ApiKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiClientConfigTest {
    private val key = ApiKey("sk-test")
    private val complete = AiSettings(provider = "openai", baseUrl = "https://api.openai.com/v1", model = "m")

    @Test
    fun allSetGivesTheConfig() {
        val config = aiClientConfigOrNull(complete, key)
        assertEquals(AiClientConfig("https://api.openai.com/v1", "m", key), config)
    }

    @Test
    fun aMissingOrUnknownProviderGivesNull() {
        assertNull(aiClientConfigOrNull(complete.copy(provider = null), key))
        assertNull(aiClientConfigOrNull(complete.copy(provider = "mystery"), key))
    }

    @Test
    fun aMissingOrNonHttpsUrlGivesNull() {
        assertNull(aiClientConfigOrNull(complete.copy(baseUrl = null), key))
        assertNull(aiClientConfigOrNull(complete.copy(baseUrl = "http://api.openai.com/v1"), key))
    }

    @Test
    fun aMissingOrBlankModelGivesNull() {
        assertNull(aiClientConfigOrNull(complete.copy(model = null), key))
        assertNull(aiClientConfigOrNull(complete.copy(model = "  "), key))
    }

    @Test
    fun noKeyGivesNull() {
        assertNull(aiClientConfigOrNull(complete, null))
    }
}
