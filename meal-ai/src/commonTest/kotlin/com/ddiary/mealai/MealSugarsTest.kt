package com.ddiary.mealai

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// T05.21: free sugars per unit in MEAL mode, and the shared sugars-versus-carbs check in both modes.
class MealSugarsTest {
    @Test
    fun aMealComponentWithSugarsMapsToTheShare() = runTest {
        assertEquals(0.25, meal(carbs = 20.0, sugars = "5.0") ?: -1.0, 1e-9)
    }

    @Test
    fun unknownOrMissingSugarsAndZeroCarbsGiveNoShare() = runTest {
        assertNull(meal(carbs = 20.0, sugars = "null"))
        assertNull(meal(carbs = 0.0, sugars = "0.0"))
        val withoutField = draft(carbs = 20.0, sugars = "1").replace(""", "sugars_per_unit_g": 1""", "")
        assertTrue(!withoutField.contains("sugars_per_unit_g"), withoutField)
        assertNull(success(analyze(withoutField)).draft.components.single().sugarsShare)
    }

    @Test
    fun sugarsWithinTheToleranceAboveCarbsAreClampedToOne() = runTest {
        assertEquals(1.0, meal(carbs = 20.0, sugars = "20.9"))
        assertEquals(1.0, meal(carbs = 2.0, sugars = "2.4"))
    }

    @Test
    fun sugarsAboveCarbsBeyondTheToleranceAreRejectedThroughTheRetryPath() = runTest {
        // 5 % of 100 g carbs is 5 g, so 105.1 g of sugars is out; 0.5 g floor does not apply here.
        val feedback = rejectedFeedback(draft(carbs = 100.0, sugars = "105.1"))

        assertTrue(feedback.contains("Component[0] sugars_per_unit_g"), feedback)
    }

    @Test
    fun smallCarbsUseTheHalfGramFloorOfTheTolerance() = runTest {
        val feedback = rejectedFeedback(draft(carbs = 2.0, sugars = "2.6"))

        assertTrue(feedback.contains("Component[0] sugars_per_unit_g"), feedback)
    }

    @Test
    fun negativeSugarsAreRejectedThroughTheRetryPath() = runTest {
        val feedback = rejectedFeedback(draft(carbs = 20.0, sugars = "-1.0"))

        assertTrue(feedback.contains("Component[0] sugars_per_unit_g"), feedback)
    }

    @Test
    fun labelModeRejectsSugarsBeyondTheToleranceToo() = runTest {
        val photo = LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")
        val fake = FakeLlmClient { LlmResponse(rawOutput = draft(unit = "g", carbs = 0.5, sugars = "1.2")) }
        val result = MealVisionAnalyzer(fake).analyze(
            MealAnalysisInput(photos = listOf(photo), mode = MealAnalysisMode.LABEL),
        )

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(3, fake.requests.size)
    }

    @Test
    fun mealPromptAsksForSugarsAndLabelPromptKeepsItsOwnInstruction() {
        val meal = MealPrompts.buildSystemPrompt("en", MealAnalysisMode.MEAL)
        val label = MealPrompts.buildSystemPrompt("en", MealAnalysisMode.LABEL)

        assertTrue(meal.contains("sugars_per_unit_g"), meal)
        assertTrue(!meal.contains("Set sugars_per_unit_g to null"), meal)
        assertTrue(meal.contains("null when you cannot tell"), meal)
        assertTrue(label.contains("\"of which sugars\" per 1 g"), label)
    }

    @Test
    fun aMealDraftKeepsItsShareThroughAClarificationRound() = runTest {
        val previous = listOf(
            MealComponent(
                name = "Dates",
                naturalUnit = NaturalUnit.PIECE,
                unitCount = 4.0,
                macrosPerUnit = Macronutrients(carbsGrams = 6.0, proteinGrams = 0.1, fatGrams = 0.0),
                macroSource = MacroSource.LLM,
                sugarsShare = 0.9,
            ),
        )
        val fake = FakeLlmClient { LlmResponse(rawOutput = draft(unit = "piece", carbs = 6.0, sugars = "5.4")) }
        val result = MealVisionAnalyzer(fake).analyze(
            MealAnalysisInput(text = "dates", previousDraft = previous, clarification = "it was 4 dates"),
        )

        assertEquals(0.9, success(result).draft.components.single().sugarsShare ?: -1.0, 1e-9)
        val user = (fake.requests.single().messages.last() as LlmMessage.User).text.orEmpty()
        assertTrue(user.contains("sugars share 0.9"), user)
        val encoded = MealDraftJson.encodeComponents(previous)
        assertTrue(encoded.contains("sugars_per_unit_g"), encoded)
    }

    private suspend fun rejectedFeedback(raw: String): String {
        val fake = FakeLlmClient { LlmResponse(rawOutput = raw) }
        val result = MealVisionAnalyzer(fake).analyze(MealAnalysisInput(text = "food"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(3, fake.requests.size)
        return (fake.requests[1].messages.last() as LlmMessage.User).text.orEmpty()
    }

    private suspend fun analyze(raw: String) =
        MealVisionAnalyzer(FakeLlmClient { LlmResponse(rawOutput = raw) }).analyze(MealAnalysisInput(text = "food"))

    private fun success(result: MealAnalysisResult) = assertIs<MealAnalysisResult.Success>(result)

    private suspend fun meal(carbs: Double, sugars: String): Double? =
        success(analyze(draft(carbs = carbs, sugars = sugars))).draft.components.single().sugarsShare

    private fun draft(unit: String = "piece", carbs: Double, sugars: String): String = """
        {"dish_name": "Food", "components": [
          {"name": "Food", "is_dish": false, "natural_unit": "$unit", "unit_count": 2.0,
           "carbs_per_unit_g": $carbs, "protein_per_unit_g": 0.02,
           "fat_per_unit_g": 0.0, "total_grams": null, "texture": "unknown", "sugars_per_unit_g": $sugars}],
         "confidence": "medium", "notes": "ok"}
    """.trimIndent()
}
