package com.ddiary.llm.openaicompat

import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponseSchema
import com.ddiary.llm.LlmStreamEvent
import com.ddiary.llm.LlmTransportException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.writeStringUtf8
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OpenAiCompatRetryTest {

    private val request = LlmRequest(
        messages = listOf(LlmMessage.User(text = "Apple")),
        responseSchema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}"""),
    )

    @Test
    fun doesNotRetryAfterTheStreamFailsMidway() = runTest {
        var hits = 0
        val delays = mutableListOf<Long>()
        val client = client(delays) {
            hits++
            val body = CoroutineScope(SupervisorJob()).writer {
                channel.writeStringUtf8("""data: {"choices":[{"index":0,"delta":{"content":"{"}}]}""" + "\n\n")
                channel.flush()
                delay(100)
                throw IOException("connection reset")
            }
            respond(body.channel, HttpStatusCode.OK)
        }
        val received = mutableListOf<LlmStreamEvent>()

        val failure = assertFailsWith<LlmTransportException> { client.stream(request).toList(received) }

        assertEquals(1, received.size)
        assertEquals(1, hits)
        assertEquals(1, failure.attempts)
        assertTrue(delays.isEmpty())
    }

    @Test
    fun retriesNetworkFailuresAndTimeoutsUntilTheLimit() = runTest {
        val errors = mapOf(
            "Network failure communicating with LLM provider" to IOException("unreachable"),
            "LLM request timed out" to HttpRequestTimeoutException("http://localhost", 1L),
        )
        for ((message, error) in errors) {
            for (streaming in listOf(false, true)) {
                var hits = 0
                val delays = mutableListOf<Long>()
                val client = client(delays) {
                    hits++
                    throw error
                }

                val failure = assertFailsWith<LlmTransportException> {
                    if (streaming) client.stream(request).toList() else client.complete(request)
                }

                assertEquals(message, failure.message)
                assertEquals(4, hits)
                assertEquals(4, failure.attempts)
                assertEquals(3, delays.size)
            }
        }
    }

    @Test
    fun streamRecoversFromAFailureBeforeStreamingStarts() = runTest {
        var hits = 0
        val client = client(mutableListOf()) {
            hits++
            if (hits == 1) throw IOException("unreachable")
            respond("data: [DONE]\n\n", HttpStatusCode.OK)
        }

        val events = client.stream(request).toList()

        assertEquals(2, assertIs<LlmStreamEvent.Done>(events.last()).response.attempts)
    }

    private fun client(
        delays: MutableList<Long>,
        handler: io.ktor.client.engine.mock.MockRequestHandler,
    ): OpenAiCompatLlmClient = OpenAiCompatLlmClient(
        config = OpenAiCompatConfig(baseUrl = "http://localhost:11434/v1", model = "llama3"),
        httpClient = HttpClient(MockEngine(handler)),
        delayFn = { delays.add(it) },
    )
}
