package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class ApiKeyTest {

    private data class ProviderConfig(val provider: String, val apiKey: ApiKey)

    private fun syntheticGithubToken(): String = "ghp_" + "0".repeat(36)

    private fun syntheticOpenAiKey(): String = "sk-" + "a".repeat(32)

    private fun assertRejectedWithoutLeak(invalidInput: String, secretFragment: String) {
        val error = assertFailsWith<IllegalArgumentException> { ApiKey(invalidInput) }
        val message = assertNotNull(error.message)
        assertFalse(message.contains(secretFragment))
        assertFalse(message.contains(invalidInput))
    }

    @Test
    fun holdsRawValueAndMasksToStringAndStringTemplates() {
        val cases = listOf(
            "github" to syntheticGithubToken(),
            "openai" to syntheticOpenAiKey(),
        )

        for ((provider, secret) in cases) {
            val apiKey = ApiKey(secret)

            assertEquals(secret, apiKey.value)
            assertEquals("ApiKey(***)", apiKey.toString())
            assertFalse(apiKey.toString().contains(secret))

            val interpolated = "using $apiKey"
            assertEquals("using ApiKey(***)", interpolated)
            assertFalse(interpolated.contains(secret))

            val holderString = ProviderConfig(provider, apiKey).toString()
            assertEquals("ProviderConfig(provider=$provider, apiKey=ApiKey(***))", holderString)
            assertFalse(holderString.contains(secret))
        }
    }

    @Test
    fun rejectsBlankInputWithStaticErrorMessage() {
        val blankInputs = listOf("", " ", "   ", "\t\n")
        for (input in blankInputs) {
            val error = assertFailsWith<IllegalArgumentException> { ApiKey(input) }
            assertNotNull(error.message)
        }
    }

    @Test
    fun rejectsWhitespaceWithoutLeakingSecretInExceptionMessage() {
        val githubSecret = syntheticGithubToken()
        val openAiSecret = syntheticOpenAiKey()

        val invalidInputs = listOf(
            "$githubSecret " to githubSecret,
            " $openAiSecret" to openAiSecret,
            "$githubSecret\t" to githubSecret,
            "${openAiSecret.take(10)} ${openAiSecret.drop(10)}" to openAiSecret.take(10),
        )

        for ((invalidInput, secretFragment) in invalidInputs) {
            assertRejectedWithoutLeak(invalidInput, secretFragment)
        }
    }

    @Test
    fun rejectsAsciiControlCharactersWithoutLeakingSecretInExceptionMessage() {
        val githubSecret = syntheticGithubToken()
        val openAiSecret = syntheticOpenAiKey()

        val invalidInputs = listOf(
            "$githubSecret\u0000" to githubSecret,
            "$openAiSecret\u001F" to openAiSecret,
            "$githubSecret\u007F" to githubSecret,
            "$openAiSecret\n" to openAiSecret,
            "$githubSecret\r" to githubSecret,
        )

        for ((invalidInput, secretFragment) in invalidInputs) {
            assertRejectedWithoutLeak(invalidInput, secretFragment)
        }
    }

    @Test
    fun acceptsPrintableAsciiBoundaryCharacters() {
        val boundaryKey = ApiKey("!~")
        assertEquals("!~", boundaryKey.value)
    }

    @Test
    fun usesValueBasedEqualityAndHashCode() {
        val first = ApiKey(syntheticGithubToken())
        val sameValue = ApiKey(syntheticGithubToken())
        val differentValue = ApiKey(syntheticOpenAiKey())

        assertEquals(first, first)
        assertEquals(first, sameValue)
        assertEquals(first.hashCode(), sameValue.hashCode())
        assertNotEquals(first, differentValue)
        val nullOther: Any? = null
        assertNotEquals<Any?>(first, nullOther)
        assertNotEquals<Any>(first, syntheticGithubToken())
    }
}
