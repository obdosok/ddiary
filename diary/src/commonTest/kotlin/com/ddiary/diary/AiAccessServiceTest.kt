package com.ddiary.diary

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretStoreError
import com.ddiary.common.TraceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class AiAccessServiceTest {
    private val trace = TraceId("00000000-0000-4000-8000-000000000001")

    private suspend fun AiHarness.configure(baseUrl: String = "https://api.openai.com/v1", withKey: Boolean = true) {
        settings.setAiProvider("openai", baseUrl, "some-model")
        if (withKey) access.saveKey(trace, ApiKey("sk-test"))
    }

    @Test
    fun isNotSetUpUntilProviderModelAndKeyExist() = runTest {
        val harness = AiHarness()
        assertEquals(AiAvailability.NotSetUp, harness.access.availability.first())

        harness.configure(withKey = false)
        assertEquals(AiAvailability.NotSetUp, harness.access.availability.first())

        harness.access.saveKey(trace, ApiKey("sk-test"))
        assertEquals(AiAvailability.NeedsConsent("OpenAI", "api.openai.com"), harness.access.availability.first())
    }

    @Test
    fun aPlainHttpOrBlankModelIsNotSetUp() = runTest {
        val harness = AiHarness()
        harness.configure(baseUrl = "http://example.com/v1")
        assertEquals(AiAvailability.NotSetUp, harness.access.availability.first())

        harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "  ")
        assertEquals(AiAvailability.NotSetUp, harness.access.availability.first())
    }

    @Test
    fun agreeingMakesItReadyAndStoresTheHostAndTime() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.access.agreeToConsent("api.openai.com")

        assertEquals(AiAvailability.Ready, harness.access.availability.first())
        val saved = harness.settings.observeAiSettings().first()
        assertEquals("api.openai.com", saved.consentHost)
        assertEquals(1_000L, saved.consentAtMs)
    }

    @Test
    fun aHostChangeAsksForConsentAgainNamingTheCustomHost() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.access.agreeToConsent("api.openai.com")

        harness.settings.setAiProvider("custom", "https://Llm.Example.com/v1/secret-path", "m")
        val expected = AiAvailability.NeedsConsent("llm.example.com", "llm.example.com")
        assertEquals(expected, harness.access.availability.first())
    }

    @Test
    fun withdrawingClearsConsentButKeepsTheKey() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.access.agreeToConsent("api.openai.com")
        harness.access.withdrawConsent()

        assertNull(harness.settings.observeAiSettings().first().consentHost)
        assertEquals(true, harness.access.keySaved.first())
        assertEquals(AiAvailability.NeedsConsent("OpenAI", "api.openai.com"), harness.access.availability.first())
    }

    @Test
    fun removingTheKeyKeepsConsent() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.access.agreeToConsent("api.openai.com")
        harness.access.removeKey(trace)

        assertEquals(AiAvailability.NotSetUp, harness.access.availability.first())
        assertEquals("api.openai.com", harness.settings.observeAiSettings().first().consentHost)
    }

    @Test
    fun anUnreadableKeyReadsAsNoKey() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.secrets.failure = SecretStoreError.STORAGE_FAILED
        harness.access.saveKey(trace, ApiKey("other"))

        assertEquals(false, harness.access.keySaved.first())
    }

    @Test
    fun agreeingWithoutAnHttpsHostStoresNothing() = runTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("custom", "http://example.com", "m")

        assertEquals(false, harness.access.agreeToConsent("example.com"))
        assertNull(harness.settings.observeAiSettings().first().consentHost)
    }

    @Test
    fun agreeingStoresConsentOnlyForTheCurrentHost() = runTest {
        val harness = AiHarness()
        harness.configure()

        assertEquals(true, harness.access.agreeToConsent("api.openai.com"))
        assertEquals("api.openai.com", harness.settings.observeAiSettings().first().consentHost)
    }

    @Test
    fun agreeingForAHostThatIsNoLongerCurrentStoresNothing() = runTest {
        val harness = AiHarness()
        harness.configure()
        harness.settings.setAiProvider("custom", "https://other.example.com/v1", "m")

        assertEquals(false, harness.access.agreeToConsent("api.openai.com"))
        assertNull(harness.settings.observeAiSettings().first().consentHost)
        assertNull(harness.settings.observeAiSettings().first().consentAtMs)
    }
}
