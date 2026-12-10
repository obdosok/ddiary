package com.ddiary.mealai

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
    fun llmRequestAcceptsTextOnlyPhotoOnlyOrBoth() {
        val schema = """{"type":"object"}"""
        val photo = LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")

        val textOnly = LlmRequest(text = "Oatmeal with berries", jsonSchema = schema)
        val photoOnly = LlmRequest(text = "", jsonSchema = schema, photo = photo)
        val both = LlmRequest(text = "Lunch plate", jsonSchema = schema, photo = photo)

        assertEquals("Oatmeal with berries", textOnly.text)
        assertEquals(null, textOnly.photo)
        assertEquals(photo, photoOnly.photo)
        assertEquals(photo, both.photo)
    }

    @Test
    fun llmRequestRejectsBlankTextWithoutPhoto() {
        val schema = """{"type":"object"}"""

        assertFailsWith<IllegalArgumentException> {
            LlmRequest(text = "", jsonSchema = schema, photo = null)
        }
        assertFailsWith<IllegalArgumentException> {
            LlmRequest(text = "   ", jsonSchema = schema, photo = null)
        }
    }

    @Test
    fun llmRequestRejectsBlankJsonSchema() {
        assertFailsWith<IllegalArgumentException> {
            LlmRequest(text = "Apple", jsonSchema = "")
        }
        assertFailsWith<IllegalArgumentException> {
            LlmRequest(text = "Apple", jsonSchema = "  \t\n ")
        }
    }

    @Test
    fun fakeLlmClientReturnsDeterministicResponseAndRecordsRequest() = runTest {
        val expectedOutput = """{"items":[{"name":"oatmeal","carbs":30}]}"""
        val fake = FakeLlmClient { LlmResponse(rawOutput = expectedOutput) }
        val client: LlmClient = fake
        val request = LlmRequest(
            text = "Bowl of oatmeal",
            jsonSchema = """{"type":"object"}""",
            photo = LlmImage(bytes = byteArrayOf(1, 2, 3, 4), mimeType = "image/jpeg"),
        )

        val response = client.complete(request)

        assertEquals(LlmResponse(rawOutput = expectedOutput), response)
        assertEquals(listOf(request), fake.requests)
    }
}
