package com.ddiary.llm.openaicompat

import com.ddiary.common.ApiKey
import com.ddiary.llm.LlmFinishReason
import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponseSchema
import com.ddiary.llm.LlmStreamEvent
import com.ddiary.llm.LlmToolDefinition
import com.ddiary.llm.LlmTransportException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenAiCompatLlmClientTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun sendsCrossProviderDefaultsCompatibleWithOpenAiClaudeAndOllama() = runTest {
        var capturedBody = ""
        var capturedAuth: String? = null
        var capturedUrl = ""

        val mockEngine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedAuth = request.headers[HttpHeaders.Authorization]
            capturedBody = request.body.toByteArray().decodeToString()
            respond(
                content = claudeStopResponseJson(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val client = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(
                baseUrl = "https://api.anthropic.com/v1/",
                model = "claude-sonnet-4-5",
                apiKey = ApiKey("sk-ant-test-key"),
            ),
            httpClient = HttpClient(mockEngine),
            delayFn = { },
        )

        val response = client.complete(multimodalRequestWithTool())

        assertEquals("https://api.anthropic.com/v1/chat/completions", capturedUrl)
        assertEquals("Bearer sk-ant-test-key", capturedAuth)
        assertEquals("""{"dish_name":"Apple"}""", response.rawOutput)
        assertEquals(LlmFinishReason.STOP, response.finishReason)
        assertEquals(120, response.usage?.inputTokens)
        assertEquals(35, response.usage?.outputTokens)
        assertEquals("claude-sonnet-4-5", response.model)

        assertCrossProviderRequestDefaults(capturedBody)
    }

    private fun assertCrossProviderRequestDefaults(capturedBody: String) {
        val bodyObj = json.parseToJsonElement(capturedBody).jsonObject
        assertEquals("claude-sonnet-4-5", bodyObj["model"]?.jsonPrimitive?.content)
        assertEquals(4096, bodyObj["max_tokens"]?.jsonPrimitive?.int)
        assertNull(bodyObj["temperature"], "temperature must not be sent")
        assertNull(bodyObj["top_p"], "top_p must not be sent")
        assertEquals("auto", bodyObj["tool_choice"]?.jsonPrimitive?.content)

        val responseFormat = bodyObj["response_format"]!!.jsonObject
        assertEquals("json_schema", responseFormat["type"]?.jsonPrimitive?.content)
        val jsonSchema = responseFormat["json_schema"]!!.jsonObject
        assertEquals(true, jsonSchema["strict"]?.jsonPrimitive?.boolean)
        assertEquals("meal_draft", jsonSchema["name"]?.jsonPrimitive?.content)

        val userContent = bodyObj["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonArray
        val imagePart = userContent.first { it.jsonObject["type"]?.jsonPrimitive?.content == "image_url" }
        val imageUrl = imagePart.jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        assertTrue(imageUrl.startsWith("data:image/jpeg;base64,"))
    }

    private fun claudeStopResponseJson(): String = """
        {
          "model": "claude-sonnet-4-5",
          "choices": [
            {
              "index": 0,
              "message": { "role": "assistant", "content": "{\"dish_name\":\"Apple\"}" },
              "finish_reason": "stop"
            }
          ],
          "usage": { "prompt_tokens": 120, "completion_tokens": 35 }
        }
    """.trimIndent()

    private fun multimodalRequestWithTool(): LlmRequest = LlmRequest(
        messages = listOf(
            LlmMessage.System("Estimate macros."),
            LlmMessage.User(
                text = "Apple",
                photos = listOf(LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")),
            ),
        ),
        responseSchema = LlmResponseSchema(
            name = "meal_draft",
            jsonSchema = """{"type":"object","properties":{"dish_name":{"type":"string"}},""" +
                """"required":["dish_name"],"additionalProperties":false}""",
        ),
        tools = listOf(
            LlmToolDefinition(
                name = "lookup_food_defaults",
                description = "Lookup food defaults",
                parametersJsonSchema = """{"type":"object","properties":{"query":{"type":"string"}},""" +
                    """"required":["query"],"additionalProperties":false}""",
            ),
        ),
    )

    @Test
    fun threePhotosFollowTheTextPartInCaptureOrder() = runTest {
        var capturedBody = ""
        val mockEngine = MockEngine { request ->
            capturedBody = request.body.toByteArray().decodeToString()
            respond(
                content = claudeStopResponseJson(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val client = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1/", model = "gpt-4o-mini"),
            httpClient = HttpClient(mockEngine),
            delayFn = { },
        )

        client.complete(
            LlmRequest(
                messages = listOf(
                    LlmMessage.User(
                        text = "Plate, label and leftovers",
                        photos = listOf(
                            LlmImage(bytes = byteArrayOf(1, 1), mimeType = "image/jpeg"),
                            LlmImage(bytes = byteArrayOf(2, 2), mimeType = "image/jpeg"),
                            LlmImage(bytes = byteArrayOf(3, 3), mimeType = "image/png"),
                        ),
                    ),
                ),
                responseSchema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}"""),
            ),
        )

        val userContent = json.parseToJsonElement(capturedBody).jsonObject["messages"]!!.jsonArray[0]
            .jsonObject["content"]!!.jsonArray
        assertEquals(4, userContent.size)
        assertEquals("text", userContent[0].jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals("Plate, label and leftovers", userContent[0].jsonObject["text"]?.jsonPrimitive?.content)
        val imageUrls = userContent.drop(1).map { part ->
            assertEquals("image_url", part.jsonObject["type"]?.jsonPrimitive?.content)
            part.jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        }
        assertEquals(
            listOf(
                "data:image/jpeg;base64,AQE=",
                "data:image/jpeg;base64,AgI=",
                "data:image/png;base64,AwM=",
            ),
            imageUrls,
        )
    }

    @Test
    fun detectsRefusalFromFinishReasonNotMessageRefusal() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """
                    {
                      "model": "claude-sonnet-4-5",
                      "choices": [
                        {
                          "index": 0,
                          "message": { "role": "assistant", "content": "", "refusal": null },
                          "finish_reason": "refusal"
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val client = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.anthropic.com/v1", model = "claude-sonnet-4-5"),
            httpClient = HttpClient(mockEngine),
            delayFn = { },
        )

        val response = client.complete(minimalRequest())

        assertEquals(LlmFinishReason.REFUSAL, response.finishReason)
    }

    @Test
    fun retriesOn429And5xxAndFailsImmediatelyOn4xx() = runTest {
        var retryableAttempts = 0
        val retryableEngine = MockEngine {
            retryableAttempts++
            if (retryableAttempts < 3) {
                val code = if (retryableAttempts == 1) {
                    HttpStatusCode.TooManyRequests
                } else {
                    HttpStatusCode.ServiceUnavailable
                }
                respond(content = """{"error":"busy"}""", status = code)
            } else {
                val okBody = """{"model":"m","choices":[{"index":0,""" +
                    """"message":{"role":"assistant","content":"{}"},"finish_reason":"stop"}]}"""
                respond(
                    content = okBody,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }
        val delays = mutableListOf<Long>()
        val retryClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "http://localhost:11434/v1", model = "llama3"),
            httpClient = HttpClient(retryableEngine),
            delayFn = { delays.add(it) },
        )

        val ok = retryClient.complete(minimalRequest())
        assertEquals("{}", ok.rawOutput)
        assertEquals(3, retryableAttempts)
        assertEquals(2, delays.size)
        assertTrue(delays[1] > delays[0], "Expected exponential backoff delays, got: $delays")

        for (nonRetryable in listOf(HttpStatusCode.BadRequest, HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
            var attempts = 0
            val failEngine = MockEngine {
                attempts++
                respond(content = """{"error":"denied"}""", status = nonRetryable)
            }
            val failClient = OpenAiCompatLlmClient(
                config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
                httpClient = HttpClient(failEngine),
                delayFn = { },
            )
            val ex = assertFailsWith<LlmTransportException> { failClient.complete(minimalRequest()) }
            assertEquals(nonRetryable.value, ex.statusCode)
            assertEquals(1, attempts, "HTTP ${nonRetryable.value} must not be retried")
        }
    }

    @Test
    fun streamsSseDeltasToolCallsAndUsageInOrder() = runTest {
        val ssePayload = listOf(
            """data: {"id":"1","model":"gpt-4o","choices":[{"index":0,""" +
                """"delta":{"content":"{\"dish_name\":"},"finish_reason":null}]}""",
            """data: {"id":"1","model":"gpt-4o","choices":[{"index":0,""" +
                """"delta":{"content":"\"Egg\"}"},"finish_reason":"stop"}]}""",
            """data: {"id":"1","model":"gpt-4o","choices":[],"usage":{"prompt_tokens":80,"completion_tokens":12}}""",
            """data: [DONE]""",
        ).joinToString("\n\n") + "\n\n"

        val mockEngine = MockEngine {
            respond(
                content = ssePayload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()),
            )
        }
        val client = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
            httpClient = HttpClient(mockEngine),
            delayFn = { },
        )

        val events = client.stream(minimalRequest()).toList()

        assertEquals(3, events.size)
        assertEquals("""{"dish_name":""", assertIs<LlmStreamEvent.Delta>(events[0]).text)
        assertEquals(""""Egg"}""", assertIs<LlmStreamEvent.Delta>(events[1]).text)
        val done = assertIs<LlmStreamEvent.Done>(events[2])
        assertEquals("""{"dish_name":"Egg"}""", done.response.rawOutput)
        assertEquals(LlmFinishReason.STOP, done.response.finishReason)
        assertEquals(80, done.response.usage?.inputTokens)
        assertEquals(12, done.response.usage?.outputTokens)
        assertFalse(done.response.model.isNullOrBlank())
    }

    @Test
    fun wrapsMalformedJsonSseAndNegativeUsageAsLlmTransportException() = runTest {
        val badJsonClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
            httpClient = HttpClient(MockEngine { respond("{not-valid-json", HttpStatusCode.OK) }),
            delayFn = { },
        )
        val badSseClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
            httpClient = HttpClient(MockEngine { respond("data: {broken-chunk\n\n", HttpStatusCode.OK) }),
            delayFn = { },
        )
        val negativeUsageBody = """{"model":"gpt-4o","choices":[{"index":0,""" +
            """"message":{"role":"assistant","content":"{}"},"finish_reason":"stop"}],""" +
            """"usage":{"prompt_tokens":-5,"completion_tokens":10}}"""
        val negativeUsageClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
            httpClient = HttpClient(MockEngine { respond(negativeUsageBody, HttpStatusCode.OK) }),
            delayFn = { },
        )

        assertFailsWith<LlmTransportException> { badJsonClient.complete(minimalRequest()) }
        assertFailsWith<LlmTransportException> { badSseClient.stream(minimalRequest()).toList() }
        assertFailsWith<LlmTransportException> { negativeUsageClient.complete(minimalRequest()) }
    }

    @Test
    fun respectsRequestMaxAttemptsAndReportsActualAttemptCount() = runTest {
        var alwaysFailHits = 0
        val alwaysFailClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(
                baseUrl = "https://api.openai.com/v1",
                model = "gpt-4o",
                maxRetries = 3,
            ),
            httpClient = HttpClient(
                MockEngine {
                    alwaysFailHits++
                    respond("""{"error":"busy"}""", HttpStatusCode.ServiceUnavailable)
                },
            ),
            delayFn = { },
        )
        val cappedEx = assertFailsWith<LlmTransportException> {
            alwaysFailClient.complete(minimalRequest().copy(maxAttempts = 2))
        }
        assertEquals(2, alwaysFailHits)
        assertEquals(2, cappedEx.attempts)

        var flakyHits = 0
        val flakyClient = OpenAiCompatLlmClient(
            config = OpenAiCompatConfig(baseUrl = "https://api.openai.com/v1", model = "gpt-4o"),
            httpClient = HttpClient(
                MockEngine {
                    flakyHits++
                    if (flakyHits == 1) {
                        respond("""{"error":"rate"}""", HttpStatusCode.TooManyRequests)
                    } else {
                        val sse = """data: {"model":"gpt-4o","choices":[{"index":0,""" +
                            """"delta":{"content":"{}"},"finish_reason":"stop"}]}""" + "\n\ndata: [DONE]\n\n"
                        respond(
                            content = sse,
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()),
                        )
                    }
                },
            ),
            delayFn = { },
        )
        val events = flakyClient.stream(minimalRequest().copy(maxAttempts = 3)).toList()
        val done = assertIs<LlmStreamEvent.Done>(events.last())
        assertEquals(2, flakyHits)
        assertEquals(2, done.response.attempts)
    }

    private fun minimalRequest(): LlmRequest = LlmRequest(
        messages = listOf(LlmMessage.User(text = "Apple")),
        responseSchema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}"""),
    )
}
