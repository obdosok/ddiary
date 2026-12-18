package com.ddiary.mealai.cli

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DecisionCliTest {
    private val openAiKey = "sk-" + "o".repeat(24)
    private val geminiKey = "gm-" + "g".repeat(24)
    private val env = mapOf("DECISION_OPENAI_API_KEY" to openAiKey, "DECISION_GEMINI_API_KEY" to geminiKey)
    private val scenarioPath: String =
        Path.of(requireNotNull(javaClass.getResource("/decide/decide-scenarios-v1.json")).toURI()).toString()

    private val fullOpenAi = """{"answers":[
        {"type":"predicate","name":"is_food","probability":0.9},
        {"type":"choice","name":"kind","choice":"plate","probabilities":[{"value":"plate","probability":0.9}]},
        {"type":"score","name":"item_count","score":0,"probabilities":[{"label":"one","probability":0.8,"value":0}]},
        {"type":"predicate","name":"mixed_dish","probability":0.1},
        {"type":"predicate","name":"has_instructions","probability":0.05}],
        "usage":{"input_tokens":100}}"""

    private val fullGemini = """{"answers":{
        "is_food":{"type":"noul","noul":0.9},
        "kind":{"type":"choice","choice":"plate","probabilities":{"plate":0.9}},
        "item_count":{"type":"score","score":0,"probabilities":{"0":0.8}},
        "mixed_dish":{"type":"noul","noul":0.1},
        "has_instructions":{"type":"noul","noul":0.05}},
        "usage":{"total_input_tokens":80}}"""

    private suspend fun run(
        args: Array<String>,
        engine: MockEngine,
        environment: Map<String, String> = env,
    ): Pair<Int, String> {
        val lines = mutableListOf<String>()
        val code = MealAiCli.run(args, environment, { HttpClient(engine) }, lines::add)
        return code to lines.joinToString("\n")
    }

    @Test
    fun decideFlagsParseAndRunAlone() {
        val parsed = CliConfigParser.parseArgs(arrayOf("--decide", "s.json", "--provider", "gemini"))
        assertNull(parsed.error)
        assertEquals("s.json", parsed.decideFile)
        assertEquals("gemini", parsed.decideProvider)
        assertNull(CliConfigParser.parseArgs(arrayOf("--decide", "s.json")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--decide", "s.json", "--text", "x")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--provider", "openai")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--decide", "s.json", "--provider", "other")).error)
        assertNotNull(CliConfigParser.parseArgs(arrayOf("--decide")).error)
    }

    @Test
    fun committedScenarioFileLoadsWithRussianAndInjectionCases() {
        val cases = DecisionScenarios.load(Path.of(scenarioPath))

        assertTrue(cases.size >= 20)
        assertTrue(cases.any { c -> c.input.text.orEmpty().any { it in '\u0400'..'\u04FF' } })
        assertTrue(cases.any { it.expected["has_instructions"] == "true" })
        assertTrue(cases.any { it.expected["is_food"] == "false" })
        assertTrue(cases.all { it.input.image == null })
    }

    @Test
    fun bothProvidersRunEveryCaseAndPrintRowsAndASummaryWithoutKeys() = runBlocking<Unit> {
        val bodies = mutableListOf<String>()
        val engine = MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            respond(if (request.url.host == "api.openai.com") fullOpenAi else fullGemini, HttpStatusCode.OK)
        }
        val caseCount = DecisionScenarios.load(Path.of(scenarioPath)).size

        val (code, output) = run(arrayOf("--decide", scenarioPath), engine)

        assertEquals(0, code, output)
        assertEquals(caseCount * 2, bodies.size)
        assertEquals(caseCount * 2, output.lines().count { it.startsWith("case=") })
        assertTrue(output.contains("question | provider | cases | failed | acc@0.50"), output)
        assertTrue(output.contains("is_food | openai |") && output.contains("is_food | gemini |"), output)
        assertTrue(output.contains("openaiKey=ApiKey(***) geminiKey=ApiKey(***)"), output)
        assertFalse(output.contains(openAiKey) || output.contains(geminiKey), output)
        assertFalse(bodies.any { it.contains(openAiKey) || it.contains(geminiKey) })
    }

    @Test
    fun russianTextReachesTheRequestBodyAsUtf8() = runBlocking<Unit> {
        val cases = DecisionScenarios.load(Path.of(scenarioPath))
        val russian = cases.first { it.id == "food-ru-mixed" }.input.text.orEmpty()
        val bytes = mutableListOf<ByteArray>()
        val engine = MockEngine { request ->
            bytes += request.body.toByteArray()
            respond(fullOpenAi, HttpStatusCode.OK)
        }

        run(arrayOf("--decide", scenarioPath, "--provider", "openai"), engine)

        assertTrue(russian.isNotBlank())
        assertTrue(bytes.any { it.decodeToString().contains(russian) })
    }

    @Test
    fun aSingleProviderNeedsOnlyItsOwnKey() = runBlocking<Unit> {
        val hosts = mutableSetOf<String>()
        val engine = MockEngine { request ->
            hosts += request.url.host
            respond(fullGemini, HttpStatusCode.OK)
        }

        val (code, output) = run(
            arrayOf("--decide", scenarioPath, "--provider", "gemini"),
            engine,
            mapOf("DECISION_GEMINI_API_KEY" to geminiKey),
        )

        assertEquals(0, code, output)
        assertEquals(setOf("generativelanguage.googleapis.com"), hosts)
        assertFalse(output.contains(geminiKey))
    }

    @Test
    fun failedCallsAreRowsAndCountedInTheSummary() = runBlocking<Unit> {
        val engine = MockEngine { respond("""{"error":{"code":"safety"}}""", HttpStatusCode.BadRequest) }

        val (code, output) = run(arrayOf("--decide", scenarioPath, "--provider", "gemini"), engine)

        assertEquals(0, code, output)
        assertTrue(output.contains("FAILED: http 400 (code=safety)"), output)
        assertTrue(output.contains("| gemini |") && output.contains("| n/a | n/a"), output)
    }

    @Test
    fun missingOrInvalidKeysAndBadScenarioFilesStopBeforeAnyRequest() = runBlocking<Unit> {
        var requests = 0
        val engine = MockEngine { requests++; respond(fullOpenAi, HttpStatusCode.OK) }
        val bad = Files.createTempFile("decide-bad", ".json").also { it.toFile().deleteOnExit() }
        Files.writeString(bad, """{"version":1,"cases":[{"id":"x","text":"t","expected":{"is_food":"maybe"}}]}""")

        val onlyOpenAi = mapOf("DECISION_OPENAI_API_KEY" to openAiKey)
        val (missingCode, missing) = run(arrayOf("--decide", scenarioPath), engine, onlyOpenAi)
        val (spaceCode, space) = run(
            arrayOf("--decide", scenarioPath, "--provider", "openai"),
            engine,
            mapOf("DECISION_OPENAI_API_KEY" to "sk bad key"),
        )
        val (badCode, badOut) = run(arrayOf("--decide", bad.toString(), "--provider", "openai"), engine)
        val (absentCode, absent) = run(arrayOf("--decide", "no-such-file.json", "--provider", "openai"), engine)

        assertEquals(listOf(1, 1, 1, 1), listOf(missingCode, spaceCode, badCode, absentCode))
        assertTrue(missing.contains("DECISION_GEMINI_API_KEY is required"), missing)
        assertTrue(space.startsWith("Error:") && !space.contains("sk bad key"), space)
        assertTrue(badOut.contains("invalid scenario file") && badOut.contains("maybe"), badOut)
        assertTrue(absent.contains("cannot read scenario file"), absent)
        assertEquals(0, requests)
    }

    @Test
    fun anImageCaseIsLoadedRelativeToTheScenarioFile() = runBlocking<Unit> {
        val dir = Files.createTempDirectory("decide-img")
        Files.write(dir.resolve("plate.jpg"), byteArrayOf(1, 2, 3))
        val file = dir.resolve("s.json")
        Files.writeString(
            file,
            """{"version":1,"cases":[{"id":"p","image":"plate.jpg","expected":{"is_food":"true"}}]}""",
        )
        val bodies = mutableListOf<String>()
        val engine = MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            respond(fullOpenAi, HttpStatusCode.OK)
        }

        val (code, output) = run(arrayOf("--decide", file.toString(), "--provider", "openai"), engine)

        assertEquals(0, code, output)
        assertTrue(bodies.single().contains("data:image/jpeg;base64,AQID"), bodies.single())
        dir.toFile().deleteRecursively()
    }
}
