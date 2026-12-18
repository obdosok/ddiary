package com.ddiary.mealai.cli

import com.ddiary.common.ApiKey
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DecisionClientTest {
    private val secret = "sk-" + "c".repeat(24)
    private val questions = DecisionFixtures.miniQuestions
    private val input = DecisionInput("A plate of rice", null)

    private fun client(
        provider: DecisionProvider,
        timeoutMs: Long = 5_000L,
        handler: MockRequestHandler,
    ) = DecisionClient(provider, ApiKey(secret), HttpClient(MockEngine(handler)), timeoutMs)

    @Test
    fun openAiSendsTheBearerKeyToTheDecisionsUrlAndDecodes() = runBlocking<Unit> {
        var seen: HttpRequestData? = null
        var sentBody = ""
        val call = client(DecisionProvider.OPENAI) {
            seen = it
            sentBody = it.body.toByteArray().decodeToString()
            respond(DecisionFixtures.OPENAI_ANSWERS, HttpStatusCode.OK)
        }.decide(input, questions)

        assertEquals("https://api.openai.com/v1/decisions", seen?.url.toString())
        assertEquals("Bearer $secret", seen?.headers?.get(HttpHeaders.Authorization))
        assertEquals(OpenAiDecisionCodec.encode(input, questions), DecisionFixtures.json(sentBody))
        assertEquals(321L, assertIs<DecisionCall.Answered>(call).answers.inputTokens)
    }

    @Test
    fun geminiSendsTheKeyHeaderToTheDecisionsUrlAndDecodes() = runBlocking<Unit> {
        var seen: HttpRequestData? = null
        val call = client(DecisionProvider.GEMINI) {
            seen = it
            respond(DecisionFixtures.GEMINI_ANSWERS, HttpStatusCode.OK)
        }.decide(input, questions)

        assertEquals("https://generativelanguage.googleapis.com/v1beta/decisions", seen?.url.toString())
        assertEquals(secret, seen?.headers?.get("x-goog-api-key"))
        assertEquals(null, seen?.headers?.get(HttpHeaders.Authorization))
        assertEquals(210L, assertIs<DecisionCall.Answered>(call).answers.inputTokens)
    }

    @Test
    fun anyNon2xxIsAFailureWithTheStatusOnly() = runBlocking<Unit> {
        val body = """{"error":{"message":"bad key $secret and more text"}}"""
        val call = client(DecisionProvider.OPENAI) { respond(body, HttpStatusCode.InternalServerError) }
            .decide(input, questions)

        val reason = assertIs<DecisionCall.Failed>(call).reason
        assertEquals("http 500", reason)
        assertFalse(reason.contains(secret))
    }

    @Test
    fun aGeminiSafetyBlockReportsTheCodeOnly() = runBlocking<Unit> {
        val body = """{"error":{"code":"safety","message":"blocked: some echoed input text"}}"""
        val call = client(DecisionProvider.GEMINI) {
            respond(body, HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, "application/json"))
        }.decide(input, questions)

        val reason = assertIs<DecisionCall.Failed>(call).reason
        assertEquals("http 400 (code=safety)", reason)
        assertFalse(reason.contains("echoed"))
    }

    @Test
    fun anUnusableErrorCodeIsDropped() = runBlocking<Unit> {
        val body = """{"error":{"code":"a code with spaces and a very long explanation that is not a token at all"}}"""
        val call = client(DecisionProvider.GEMINI) { respond(body, HttpStatusCode.BadRequest) }.decide(input, questions)

        assertEquals("http 400", assertIs<DecisionCall.Failed>(call).reason)
    }

    @Test
    fun aMalformedSuccessBodyIsAFailureThatDoesNotEchoTheBody() = runBlocking<Unit> {
        val body = """{"answers":"top-secret-echo-$secret"}"""
        val call = client(DecisionProvider.OPENAI) { respond(body, HttpStatusCode.OK) }.decide(input, questions)

        val reason = assertIs<DecisionCall.Failed>(call).reason
        assertTrue(reason.startsWith("malformed response"), reason)
        assertFalse(reason.contains(secret))
        assertFalse(reason.contains("top-secret-echo"))
    }

    @Test
    fun aSlowServerTimesOut() = runBlocking<Unit> {
        val call = client(DecisionProvider.OPENAI, timeoutMs = 50L) {
            delay(10_000L)
            respond(DecisionFixtures.OPENAI_ANSWERS, HttpStatusCode.OK)
        }.decide(input, questions)

        assertTrue(assertIs<DecisionCall.Failed>(call).reason.startsWith("timeout"))
    }

    @Test
    fun aNetworkErrorIsAFailureWithTheClassOnly() = runBlocking<Unit> {
        val call = client(DecisionProvider.GEMINI) { throw IOException("connect to host failed, key $secret") }
            .decide(input, questions)

        val reason = assertIs<DecisionCall.Failed>(call).reason
        assertEquals("network error (IOException)", reason)
        assertFalse(reason.contains(secret))
    }

    @Test
    fun providerTextNeverReachesThePrintedFailedRow() = runBlocking<Unit> {
        val fake = "sk-FAKEKEY\\u0007" // a JSON escape of a control character, so the reply still parses
        val openAi = DecisionFixtures.OPENAI_ANSWERS
        val gemini = DecisionFixtures.GEMINI_ANSWERS
        val replies = listOf(
            DecisionProvider.OPENAI to openAi.replace("\"type\":\"predicate\"", "\"type\":\"$fake\""),
            DecisionProvider.OPENAI to openAi.replace("\"choice\":\"plate\"", "\"choice\":\"$fake\""),
            DecisionProvider.GEMINI to gemini.replace("\"type\":\"noul\"", "\"type\":\"$fake\""),
            DecisionProvider.GEMINI to gemini.replace("\"choice\":\"plate\"", "\"choice\":\"$fake\""),
        )
        replies.forEach { (provider, reply) ->
            val call = client(provider) { respond(reply, HttpStatusCode.OK) }.decide(input, questions)
            val printed = DecisionReport.renderRow(DecisionRow("c", provider, call, emptyMap()), questions)

            assertIs<DecisionCall.Failed>(call)
            assertTrue(printed.startsWith("case=c provider=${provider.id} FAILED: malformed response: "), printed)
            assertFalse(printed.contains("FAKEKEY"), printed)
            assertFalse(printed.contains('\u0007'), printed)
        }
    }
}
