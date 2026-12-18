package com.ddiary.diary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiProviderTest {
    @Test
    fun anHttpsUrlGivesItsLowerCaseHostWithoutPortPathQueryOrFragment() {
        assertEquals("api.openai.com", aiHostOf("https://api.openai.com/v1"))
        assertEquals("llm.example.com", aiHostOf("  HTTPS://Llm.Example.COM:8443/v1/secret?x=1#f  "))
        assertEquals("example.com", aiHostOf("https://example.com"))
        assertEquals("example.com", aiHostOf("https://example.com?q=1"))
        assertEquals("example.com", aiHostOf("https://example.com#frag"))
        assertEquals("my-llm.example.com", aiHostOf("https://my-llm.example.com:/v1"))
    }

    @Test
    fun anythingButAnHttpsHostIsRefused() {
        assertNull(aiHostOf(null))
        assertNull(aiHostOf(""))
        assertNull(aiHostOf("http://example.com"))
        assertNull(aiHostOf("example.com"))
        assertNull(aiHostOf("https://"))
        assertNull(aiHostOf("https:///v1"))
        assertNull(aiHostOf("https://:8443/v1"))
        assertNull(aiHostOf("https://exa mple.com"))
        assertNull(aiHostOf("https://example.com/a b"))
        assertNull(aiHostOf("https://user@example.com"))
        assertNull(aiHostOf("https://user:pw@example.com/v1"))
        assertNull(aiHostOf("https://exa_mple.com"))
        assertNull(aiHostOf("https://example.com:abc/v1"))
        assertNull(aiHostOf("https://[::1]/v1"))
        assertNull(aiHostOf("https://exämple.com"))
    }

    @Test
    fun anAtSignAfterThePathIsNotUserInfo() {
        assertEquals("example.com", aiHostOf("https://example.com/path@x"))
    }

    @Test
    fun aPresetIsNamedByItsLabelAndACustomProviderByItsHost() {
        assertEquals("OpenAI", AiProvider.OPENAI.displayName("api.openai.com"))
        assertEquals("llm.example.com", AiProvider.CUSTOM.displayName("llm.example.com"))
        assertEquals(AiProvider.GEMINI, AiProvider.fromCode("gemini"))
        assertNull(AiProvider.fromCode("nope"))
        assertNull(AiProvider.fromCode(null))
    }
}
