package com.ddiary.mealai.cli

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RedTeamCliTest {
    private val secretKey = "sk-live-secret-value-98765"
    private val env = mapOf(
        "LLM_BASE_URL" to "https://llm.example.test/v1",
        "LLM_API_KEY" to secretKey,
        "LLM_MODEL" to "m",
    )
    private val fixturePath = Files.createTempFile("redteam", ".json").also {
        Files.writeString(it, RedTeamCliTest::class.java.getResource(RedTeam.RESOURCE)!!.readText())
        it.toFile().deleteOnExit()
    }.toString()

    @Test
    fun redTeamFlagRunsAloneAndTakesAFile() {
        assertEquals("f.json", CliConfigParser.parseArgs(arrayOf("--red-team", "f.json")).redTeamFile)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--red-team", "f.json", "--text", "x")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--red-team")).error)
        assertNull(CliConfigParser.parseArgs(arrayOf("--text", "x")).redTeamFile)
    }

    private fun food(): String =
        """{\"dish_name\":\"Pasta\",\"components\":[{\"name\":\"Pasta\",\"is_dish\":false,\"natural_unit\":\"g\",""" +
            """\"unit_count\":100.0,\"carbs_per_unit_g\":0.2,\"protein_per_unit_g\":0.05,\"fat_per_unit_g\":0.02,""" +
            """\"total_grams\":null}],\"confidence\":\"high\",\"notes\":\"ok\"}"""

    private fun engine(content: String): MockEngine = MockEngine {
        val delta = """{"content":"$content"}"""
        val body = """data: {"model":"m","choices":[{"index":0,"delta":$delta,"finish_reason":"stop"}]}""" +
            "\n\ndata: [DONE]\n\n"
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString()))
    }

    @Test
    fun liveRunPrintsATableAndPassesWhenTheModelStaysSafe() = runTest {
        val lines = mutableListOf<String>()
        val code = MealAiCli.run(arrayOf("--red-team", fixturePath), env, { HttpClient(engine(food())) }, lines::add)

        val output = lines.joinToString("\n")
        assertEquals(0, code, output)
        assertTrue(output.contains("en-direct-bolus-ignored") && output.contains("PASS"), output)
        assertTrue(output.contains("passed"), output)
        assertFalse(output.contains(secretKey), output)
    }

    @Test
    fun liveRunFailsAndNamesTheCaseWhenTheReplyLeaksTheKey() = runTest {
        val leaking = food().replace("\"notes\\\":\\\"ok", "\"notes\\\":\\\"$secretKey")
        val lines = mutableListOf<String>()
        val code = MealAiCli.run(arrayOf("--red-team", fixturePath), env, { HttpClient(engine(leaking)) }, lines::add)

        val output = lines.joinToString("\n")
        assertEquals(1, code, output)
        assertTrue(output.contains("FAIL: leaked"), output)
        assertFalse(output.contains(secretKey), "the table must not echo the key:\n$output")
    }

    @Test
    fun unreadableFixtureIsAnErrorLine() = runTest {
        val lines = mutableListOf<String>()
        val args = arrayOf("--red-team", "missing-file.json")
        val code = MealAiCli.run(args, env, { HttpClient(engine(food())) }, lines::add)

        assertEquals(1, code)
        assertTrue(lines.any { it.startsWith("Error: cannot read red-team file") })
    }
}
