package com.ddiary.mealai

import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MealDraftAcceptanceTest {

    @Test
    fun acceptsConfidenceInAnyCaseWithSurroundingSpaces() = runTest {
        val cases = mapOf(
            "\"High\"" to MealConfidence.HIGH,
            "\" low \"" to MealConfidence.LOW,
            "\"MEDIUM\"" to MealConfidence.MEDIUM,
        )
        for ((raw, expected) in cases) {
            val result = analyze(draftJson(confidence = raw))

            assertEquals(expected, assertIs<MealAnalysisResult.Success>(result, raw).confidence)
        }
    }

    @Test
    fun rejectsUnknownOrNonStringConfidence() = runTest {
        for (raw in listOf("\"sure\"", "\"\"", "\"very high\"", "high", "1", "null")) {
            assertContractViolation(draftJson(confidence = raw))
        }
    }

    @Test
    fun acceptsValuesAtTheLimits() = runTest {
        val atLimits = listOf(
            draftJson(dishName = "d".repeat(120), notes = "n".repeat(200)),
            draftJson(components = List(25) { componentJson() }),
            draftJson(components = listOf(componentJson(carbs = "500.0"))),
        )
        for (json in atLimits) {
            assertIs<MealAnalysisResult.Success>(analyze(json), json)
        }
    }

    @Test
    fun rejectsEveryBrokenDraft() = runTest {
        val broken = listOf(
            "{not-json",
            "[]",
            draftJson().replaceFirst("{", "{\"extra\": 1,"),
            draftJson().replace("\"notes\"", "\"remarks\""),
            draftJson(dishName = "  "),
            draftJson(dishName = "d".repeat(121)),
            draftJson(notes = "n".repeat(201)),
            draftJson(components = emptyList()),
            draftJson(components = List(26) { componentJson() }),
            draftJson(components = listOf(componentJson(name = " "))),
            draftJson(components = listOf(componentJson(name = "n".repeat(121)))),
            draftJson(components = listOf(componentJson(unit = "egg"))),
            draftJson(components = listOf(componentJson(unit = "handful"))),
            draftJson(components = listOf(componentJson(count = "0.0"))),
            draftJson(components = listOf(componentJson(count = "NaN"))),
            draftJson(components = listOf(componentJson(carbs = "500.1"))),
            draftJson(components = listOf(componentJson(carbs = "-1.0"))),
            draftJson(components = listOf(componentJson(totalGrams = "0.0"))),
            draftJson(components = listOf(componentJson(totalGrams = "5000.1"))),
            draftJson(components = listOf(componentJson(carbs = "60.0", totalGrams = "50.0"))),
        )
        for (json in broken) {
            assertContractViolation(json)
        }
    }

    @Test
    fun namesTheFailingComponentByIndex() = runTest {
        val bad = listOf(
            componentJson(name = " "),
            componentJson(count = "0.0"),
            componentJson(carbs = "-1.0"),
        )
        for (second in bad) {
            val reason = assertContractViolation(draftJson(components = listOf(componentJson(), second)))

            assertTrue(reason.contains("Component[1]"), reason)
        }
    }

    private suspend fun analyze(json: String): MealAnalysisResult = MealVisionAnalyzer(
        client = FakeLlmClient { LlmResponse(rawOutput = json) },
        maxValidationRetries = 0,
    ).analyze(MealAnalysisInput(text = "meal"))

    private suspend fun assertContractViolation(json: String): String {
        val failure = assertIs<MealAnalysisResult.Failure>(analyze(json), json)
        return assertIs<MealAiError.ContractViolation>(failure.error, json).reason
    }

    private fun draftJson(
        dishName: String = "Egg",
        confidence: String = "\"high\"",
        notes: String = "Standard portion.",
        components: List<String> = listOf(componentJson()),
    ): String = """
        {
          "dish_name": "$dishName",
          "components": [${components.joinToString()}],
          "confidence": $confidence,
          "notes": "$notes"
        }
    """.trimIndent()

    private fun componentJson(
        name: String = "Egg",
        unit: String = "piece",
        count: String = "1.0",
        carbs: String = "0.4",
        totalGrams: String = "null",
    ): String = """
        {
          "name": "$name",
          "is_dish": false,
          "natural_unit": "$unit",
          "unit_count": $count,
          "carbs_per_unit_g": $carbs,
          "protein_per_unit_g": 6.3,
          "fat_per_unit_g": 4.8,
          "total_grams": $totalGrams
        }
    """.trimIndent()
}
