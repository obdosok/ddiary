package com.ddiary.mealai

import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MealDraftValidationTest {

    @Test
    fun acceptsLargeGramAndMlUnitCountsUpTo5000AndKeeps100CapForCountUnits() = runTest {
        val rice150g = MealVisionAnalyzer(
            client = FakeLlmClient { LlmResponse(rawOutput = singleComponentJson("g", 150.0, 0.28)) },
        ).analyze(MealAnalysisInput(text = "150 g cooked rice"))
        val water5000ml = MealVisionAnalyzer(
            client = FakeLlmClient { LlmResponse(rawOutput = singleComponentJson("ml", 5000.0, 0.0)) },
        ).analyze(MealAnalysisInput(text = "5000 ml water"))
        val over5000g = MealVisionAnalyzer(
            client = FakeLlmClient { LlmResponse(rawOutput = singleComponentJson("g", 5001.0, 0.28)) },
        ).analyze(MealAnalysisInput(text = "5001 g rice"))
        val over100Pieces = MealVisionAnalyzer(
            client = FakeLlmClient { LlmResponse(rawOutput = singleComponentJson("piece", 101.0, 1.0)) },
        ).analyze(MealAnalysisInput(text = "101 crackers"))

        val riceSuccess = assertIs<MealAnalysisResult.Success>(rice150g)
        assertEquals(150.0, riceSuccess.draft.components[0].unitCount)
        assertIs<MealAnalysisResult.Success>(water5000ml)
        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(over5000g).error)
        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(over100Pieces).error)
    }

    @Test
    fun rejectsPerGramMacrosExceedingOneGramWithOrWithoutTotalGramsAndRetries() = runTest {
        val overOneNullGrams = """
            {
              "dish_name": "Oil",
              "components": [
                {
                  "name": "Oil",
                  "is_dish": false,
                  "natural_unit": "g",
                  "unit_count": 10.0,
                  "carbs_per_unit_g": 0.2,
                  "protein_per_unit_g": 0.1,
                  "fat_per_unit_g": 0.8,
                  "total_grams": null
                }
              ],
              "confidence": "medium",
              "notes": "Assumed 10 g oil."
            }
        """.trimIndent()
        val overOneWithGrams = overOneNullGrams.replace("\"total_grams\": null", "\"total_grams\": 50.0")
        val exactOneGram = overOneNullGrams
            .replace("\"carbs_per_unit_g\": 0.2,", "\"carbs_per_unit_g\": 0.0,")
            .replace("\"protein_per_unit_g\": 0.1,", "\"protein_per_unit_g\": 0.0,")
            .replace("\"fat_per_unit_g\": 0.8,", "\"fat_per_unit_g\": 1.0,")
        val denseLiquidMl = overOneNullGrams
            .replace("\"natural_unit\": \"g\",", "\"natural_unit\": \"ml\",")
            .replace("\"carbs_per_unit_g\": 0.2,", "\"carbs_per_unit_g\": 1.2,")
            .replace("\"protein_per_unit_g\": 0.1,", "\"protein_per_unit_g\": 0.0,")
            .replace("\"fat_per_unit_g\": 0.8,", "\"fat_per_unit_g\": 0.0,")

        val nullGramsFake = FakeLlmClient { LlmResponse(rawOutput = overOneNullGrams) }
        val withGramsFake = FakeLlmClient { LlmResponse(rawOutput = overOneWithGrams) }
        val exactFake = FakeLlmClient { LlmResponse(rawOutput = exactOneGram) }
        val mlFake = FakeLlmClient { LlmResponse(rawOutput = denseLiquidMl) }

        val nullResult = MealVisionAnalyzer(client = nullGramsFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val withResult = MealVisionAnalyzer(client = withGramsFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val exactResult = MealVisionAnalyzer(client = exactFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val mlResult = MealVisionAnalyzer(client = mlFake).analyze(MealAnalysisInput(text = "10 ml honey"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(nullResult).error)
        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(withResult).error)
        assertEquals(3, nullGramsFake.requests.size)
        assertEquals(3, withGramsFake.requests.size)
        assertIs<MealAnalysisResult.Success>(exactResult)
        assertIs<MealAnalysisResult.Success>(mlResult)
        val systemPrompt = (exactFake.requests[0].messages.first() as LlmMessage.System).content
        assertTrue(systemPrompt.contains("1.0"))
    }

    @Test
    fun rejectsNegativeMacroAndSendsValidationFeedbackOnRetry() = runTest {
        val fake = FakeLlmClient { LlmResponse(rawOutput = singleComponentJson("g", 150.0, -0.28)) }

        val result = MealVisionAnalyzer(client = fake).analyze(MealAnalysisInput(text = "150 g cooked rice"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(3, fake.requests.size)
        val feedback = (fake.requests[1].messages.last() as LlmMessage.User).text.orEmpty()
        assertTrue(feedback.contains("failed validation"), feedback)
        assertTrue(feedback.contains("Component[0] macros per unit must be finite and non-negative"), feedback)
        assertFalse(feedback.contains("Cooked rice"), feedback)
    }

    private fun singleComponentJson(unit: String, count: Double, carbsPerUnit: Double): String = """
        {
          "dish_name": "Rice",
          "components": [
            {
              "name": "Cooked rice",
              "is_dish": false,
              "natural_unit": "$unit",
              "unit_count": $count,
              "carbs_per_unit_g": $carbsPerUnit,
              "protein_per_unit_g": 0.02,
              "fat_per_unit_g": 0.0,
              "total_grams": null
            }
          ],
          "confidence": "high",
          "notes": "Standard portion."
        }
    """.trimIndent()
}
