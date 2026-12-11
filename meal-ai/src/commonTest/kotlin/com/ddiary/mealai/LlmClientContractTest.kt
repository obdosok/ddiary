package com.ddiary.mealai

import com.ddiary.llm.LlmClient
import com.ddiary.llm.LlmFinishReason
import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponse
import com.ddiary.llm.LlmResponseSchema
import com.ddiary.llm.LlmStreamEvent
import com.ddiary.llm.LlmUsage
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LlmClientContractTest {

    @Test
    fun llmImageRejectsEmptyBytes() {
        assertFailsWith<IllegalArgumentException> {
            LlmImage(bytes = ByteArray(0), mimeType = "image/jpeg")
        }
    }

    @Test
    fun llmImageEnforcesMaxBytesLimit() {
        val atLimit = LlmImage(bytes = ByteArray(LlmImage.MAX_BYTES), mimeType = "image/jpeg")
        assertEquals(LlmImage.MAX_BYTES, atLimit.bytes.size)
        assertEquals(3_670_016, LlmImage.MAX_BYTES)

        assertFailsWith<IllegalArgumentException> {
            LlmImage(bytes = ByteArray(LlmImage.MAX_BYTES + 1), mimeType = "image/jpeg")
        }
    }

    @Test
    fun llmImageRejectsBlankMimeType() {
        assertFailsWith<IllegalArgumentException> {
            LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "")
        }
        assertFailsWith<IllegalArgumentException> {
            LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "   ")
        }
    }

    @Test
    fun llmImageUsesContentBasedEqualityAndHashCode() {
        val first = LlmImage(bytes = byteArrayOf(10, 20, 30), mimeType = "image/png")
        val sameContent = LlmImage(bytes = byteArrayOf(10, 20, 30), mimeType = "image/png")
        val differentBytes = LlmImage(bytes = byteArrayOf(10, 20, 31), mimeType = "image/png")
        val differentMime = LlmImage(bytes = byteArrayOf(10, 20, 30), mimeType = "image/jpeg")

        assertEquals(first, first)
        assertEquals(first, sameContent)
        assertEquals(first.hashCode(), sameContent.hashCode())
        assertNotEquals(first, differentBytes)
        assertNotEquals(first, differentMime)
        assertFalse(first.equals("not-an-image"))
    }

    @Test
    fun llmImageToStringReportsSizeAndMimeTypeWithoutRawBytes() {
        val rawMarker = "RAW_IMAGE_PAYLOAD"
        val bytes = rawMarker.encodeToByteArray()
        val image = LlmImage(bytes = bytes, mimeType = "image/jpeg")

        val rendered = image.toString()

        assertTrue(rendered.contains(bytes.size.toString()), "Expected size in toString(), got: $rendered")
        assertTrue(rendered.contains("image/jpeg"), "Expected mimeType in toString(), got: $rendered")
        assertFalse(rendered.contains(rawMarker), "toString() must not expose raw bytes: $rendered")
        assertFalse(rendered.contains(bytes[0].toString()), "toString() must not dump raw byte values: $rendered")
    }

    @Test
    fun llmRequestAcceptsMessagesWithTextPhotoAndDefaults() {
        val schema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}""")
        val photo = LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")

        val request = LlmRequest(
            messages = listOf(
                LlmMessage.System("You are a nutrition estimator."),
                LlmMessage.User(text = "Lunch plate", photo = photo),
            ),
            responseSchema = schema,
        )

        assertEquals(LlmRequest.DEFAULT_MAX_TOKENS, request.maxTokens)
        assertEquals(4096, request.maxTokens)
        assertTrue(request.tools.isEmpty())
    }

    @Test
    fun llmRequestRejectsEmptyMessagesOrNonPositiveMaxTokens() {
        val schema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}""")

        assertFailsWith<IllegalArgumentException> {
            LlmRequest(messages = emptyList(), responseSchema = schema)
        }
        assertFailsWith<IllegalArgumentException> {
            LlmRequest(
                messages = listOf(LlmMessage.User(text = "Apple")),
                responseSchema = schema,
                maxTokens = 0,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            LlmMessage.User(text = "   ", photo = null)
        }
    }

    @Test
    fun fakeLlmClientReturnsDeterministicResponseAndRecordsRequest() = runTest {
        val expectedResponse = LlmResponse(
            rawOutput = """{"dish_name":"oatmeal"}""",
            finishReason = LlmFinishReason.STOP,
            usage = LlmUsage(inputTokens = 120, outputTokens = 45),
            model = "fake-model",
            latencyMs = 15L,
        )
        val fake = FakeLlmClient { expectedResponse }
        val client: LlmClient = fake
        val request = LlmRequest(
            messages = listOf(
                LlmMessage.User(
                    text = "Bowl of oatmeal",
                    photo = LlmImage(bytes = byteArrayOf(1, 2, 3, 4), mimeType = "image/jpeg"),
                ),
            ),
            responseSchema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}"""),
        )

        val response = client.complete(request)

        assertEquals(expectedResponse, response)
        assertEquals(listOf(request), fake.requests)
    }

    @Test
    fun fakeLlmClientStreamsEventsInOrder() = runTest {
        val finalResponse = LlmResponse(
            rawOutput = """{"dish_name":"egg"}""",
            finishReason = LlmFinishReason.STOP,
            usage = LlmUsage(inputTokens = 50, outputTokens = 20),
            model = "fake-model",
            latencyMs = 10L,
        )
        val expectedEvents = listOf(
            LlmStreamEvent.ToolStart(
                callId = "call_1",
                toolName = "lookup_food_defaults",
                argumentsJson = """{"query":"egg"}""",
            ),
            LlmStreamEvent.ToolResult(
                callId = "call_1",
                toolName = "lookup_food_defaults",
                output = "egg: 6g protein",
                isError = false,
            ),
            LlmStreamEvent.Delta("""{"dish_name":"""),
            LlmStreamEvent.Delta(""""egg"}"""),
            LlmStreamEvent.Done(finalResponse),
        )
        val fake = FakeLlmClient(
            responder = { finalResponse },
            streamResponder = { expectedEvents },
        )
        val request = LlmRequest(
            messages = listOf(LlmMessage.User(text = "1 boiled egg")),
            responseSchema = LlmResponseSchema(name = "meal_draft", jsonSchema = """{"type":"object"}"""),
        )

        val actualEvents = fake.stream(request).toList()

        assertEquals(expectedEvents, actualEvents)
        assertEquals(listOf(request), fake.requests)
    }
}
