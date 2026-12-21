package com.ddiary.mealai.cli

import com.ddiary.common.AppLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealAiCliTest {

    @Test
    fun parsesEnvironmentVariablesAndMasksApiKeyInOutput() = runTest {
        val secretKey = "sk-test-super-secret-value-12345"
        val env = mapOf(
            "LLM_BASE_URL" to "https://api.openai.com/v1",
            "LLM_API_KEY" to secretKey,
            "LLM_MODEL" to "gpt-4o-mini",
            "LLM_TIMEOUT_SECONDS" to "30",
            "LLM_MAX_TOKENS" to "2048",
        )
        val draftJson = """{\"dish_name\":\"Яблоко\",\"components\":[{\"name\":\"Яблоко\",""" +
            """\"is_dish\":false,\"natural_unit\":\"piece\",\"unit_count\":1.0,\"carbs_per_unit_g\":20.0,""" +
            """\"protein_per_unit_g\":0.5,\"fat_per_unit_g\":0.3,\"total_grams\":180.0,""" +
            """\"texture\":\"solid\",\"sugars_per_unit_g\":null}],""" +
            """\"confidence\":\"high\",\"notes\":\"Среднее яблоко.\"}"""
        val sseResponse = listOf(
            """data: {"model":"gpt-4o-mini","choices":[{"index":0,""" +
                """"delta":{"content":"$draftJson"},"finish_reason":"stop"}]}""",
            """data: {"model":"gpt-4o-mini","choices":[],"usage":{"prompt_tokens":95,"completion_tokens":44}}""",
            """data: [DONE]""",
        ).joinToString("\n\n") + "\n\n"

        val mockEngine = MockEngine {
            respond(
                content = sseResponse,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()),
            )
        }

        val lines = mutableListOf<String>()
        val exitCode = MealAiCli.run(
            args = arrayOf("--text", "One medium apple", "--locale", "ru"),
            env = env,
            httpClientFactory = { HttpClient(mockEngine) },
            out = { lines.add(it) },
        )

        val output = lines.joinToString("\n")
        assertEquals(0, exitCode, "Expected exit code 0, output:\n$output")
        assertFalse(output.contains(secretKey), "Output must never contain raw API key:\n$output")
        assertTrue(output.contains("ApiKey(***)"), "Expected masked API key in output:\n$output")
        assertTrue(output.contains("Яблоко"))
        assertTrue(output.contains("texture=solid"), output)
        assertTrue(output.contains("gpt-4o-mini"))
        assertTrue(output.contains("95"))
        assertTrue(output.contains("44"))
    }

    @Test
    fun loadsSourcedFoodDefaultsFromCliJsonResource() {
        val source = JsonFoodDefaultsSource.fromClasspath()

        val eggMatches = source.lookup("egg")
        assertTrue(eggMatches.isNotEmpty(), "Expected egg entry in CLI food-defaults.json")
        assertTrue(eggMatches.all { it.source.isNotBlank() }, "Every food default must cite a source")

        val breadSlice = source.findPortionConversion("rye bread", com.ddiary.domain.meal.NaturalUnit.SLICE)
        assertEquals(32.0, breadSlice?.gramsPerUnit)
        assertEquals(null, source.findPortionConversion("unknown soup", com.ddiary.domain.meal.NaturalUnit.BOWL))
    }

    @Test
    fun matchesFoodDefaultsBySubstringOnlyAndPortionsExactly() {
        val source = JsonFoodDefaultsSource.fromClasspath()

        assertTrue(source.lookup("pineapple").isEmpty(), "pineapple must not match apple")
        assertTrue(source.lookup("eggplant").isEmpty(), "eggplant must not match egg")
        assertTrue(source.lookup("   ").isEmpty(), "blank query must return empty")

        val piece = com.ddiary.domain.meal.NaturalUnit.PIECE
        assertEquals(
            50.0,
            source.findPortionConversion("egg", piece)?.gramsPerUnit,
            "Exact alias must resolve portion conversion",
        )
        assertEquals(
            null,
            source.findPortionConversion("   ", piece),
            "Blank food must not resolve portion conversion",
        )
    }

    @Test
    fun resolvesSystemDefaultAndExplicitLocale() {
        assertEquals("ru", MealAiCli.resolveLanguageTag(AppLocale.Explicit("ru"), systemLanguageTag = "en-US"))
        assertEquals("en-US", MealAiCli.resolveLanguageTag(AppLocale.SystemDefault, systemLanguageTag = "en-US"))
    }

    @Test
    fun printsValidationRetryEventWhenDraftIsRejectedAndRetried() = runTest {
        var turn = 0
        val validDraftJson = """{\"dish_name\":\"Apple\",\"components\":[{\"name\":\"Apple\",""" +
            """\"is_dish\":false,\"natural_unit\":\"piece\",\"unit_count\":1.0,\"carbs_per_unit_g\":25.0,""" +
            """\"protein_per_unit_g\":0.5,\"fat_per_unit_g\":0.3,\"total_grams\":182.0}],""" +
            """\"confidence\":\"high\",\"notes\":\"Medium apple.\"}"""
        val mockEngine = MockEngine {
            turn++
            val content = if (turn == 1) "{broken-json" else validDraftJson
            val sse = """data: {"model":"gpt-4o-mini","choices":[{"index":0,""" +
                """"delta":{"content":"$content"},"finish_reason":"stop"}]}""" + "\n\ndata: [DONE]\n\n"
            respond(
                content = sse,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()),
            )
        }

        val lines = mutableListOf<String>()
        val exitCode = MealAiCli.run(
            args = arrayOf("--text", "1 apple", "--locale", "en"),
            env = mapOf("LLM_BASE_URL" to "https://api.openai.com/v1", "LLM_MODEL" to "gpt-4o-mini"),
            httpClientFactory = { HttpClient(mockEngine) },
            out = { lines.add(it) },
        )

        val output = lines.joinToString("\n")
        assertEquals(0, exitCode, "Expected exit 0, output:\n$output")
        assertTrue(output.contains("[validation_retry] 1:"), "Expected [validation_retry] line in:\n$output")
    }

    @Test
    fun rejectsBlankLocaleFlagCleanly() = runTest {
        val lines = mutableListOf<String>()
        val exitCode = MealAiCli.run(
            args = arrayOf("--text", "Apple", "--locale", "   "),
            env = mapOf("LLM_BASE_URL" to "http://localhost:11434/v1", "LLM_MODEL" to "llama3"),
            httpClientFactory = { HttpClient(MockEngine { error("Should not call network") }) },
            out = { lines.add(it) },
        )

        assertEquals(1, exitCode)
        assertTrue(lines.joinToString("\n").contains("Error:", ignoreCase = true))
    }

    @Test
    fun twoImageFlagsReachTheRequestPhotosInOrder() = runTest {
        val first = Files.createTempFile("meal-first-", ".jpg")
        val second = Files.createTempFile("meal-second-", ".png")
        try {
            Files.write(first, byteArrayOf(1, 1))
            Files.write(second, byteArrayOf(2, 2))
            val draftJson = """{\"dish_name\":\"Egg\",\"components\":[{\"name\":\"Egg\",""" +
                """\"is_dish\":false,\"natural_unit\":\"piece\",\"unit_count\":1.0,\"carbs_per_unit_g\":0.4,""" +
                """\"protein_per_unit_g\":6.3,\"fat_per_unit_g\":4.8,\"total_grams\":null}],""" +
                """\"confidence\":\"high\",\"notes\":\"Standard portion.\"}"""
            val bodies = mutableListOf<String>()
            val mockEngine = MockEngine { request ->
                bodies.add(request.body.toByteArray().decodeToString())
                val sse = """data: {"model":"gpt-4o-mini","choices":[{"index":0,""" +
                    """"delta":{"content":"$draftJson"},"finish_reason":"stop"}]}""" + "\n\ndata: [DONE]\n\n"
                respond(
                    content = sse,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()),
                )
            }

            val lines = mutableListOf<String>()
            val exitCode = MealAiCli.run(
                args = arrayOf(
                    "--text", "Plate", "--image", first.toString(), "--image", second.toString(), "--locale", "en",
                ),
                env = mapOf("LLM_BASE_URL" to "https://api.openai.com/v1", "LLM_MODEL" to "gpt-4o-mini"),
                httpClientFactory = { HttpClient(mockEngine) },
                out = { lines.add(it) },
            )

            assertEquals(0, exitCode, "Expected exit 0, output:\n${lines.joinToString("\n")}")
            assertEquals(1, bodies.size)
            val userContent = Json.parseToJsonElement(bodies.single()).jsonObject["messages"]!!.jsonArray
                .last().jsonObject["content"]!!.jsonArray
            val imageUrls = userContent
                .filter { it.jsonObject["type"]?.jsonPrimitive?.content == "image_url" }
                .map { it.jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content }
            assertEquals(listOf("data:image/jpeg;base64,AQE=", "data:image/png;base64,AgI="), imageUrls)
        } finally {
            Files.deleteIfExists(first)
            Files.deleteIfExists(second)
        }
    }

    @Test
    fun rejectsOversizedImageFileCleanly() = runTest {
        val tempFile = Files.createTempFile("oversized-meal-", ".jpg")
        try {
            Files.write(tempFile, ByteArray(3_670_017))
            val lines = mutableListOf<String>()
            val exitCode = MealAiCli.run(
                args = arrayOf("--text", "meal", "--image", tempFile.toString()),
                env = mapOf("LLM_BASE_URL" to "http://localhost:11434/v1", "LLM_MODEL" to "llava"),
                httpClientFactory = { HttpClient(MockEngine { error("Should not call network") }) },
                out = { lines.add(it) },
            )
            assertEquals(1, exitCode)
            assertTrue(lines.joinToString("\n").contains("exceeds", ignoreCase = true))
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }
}
