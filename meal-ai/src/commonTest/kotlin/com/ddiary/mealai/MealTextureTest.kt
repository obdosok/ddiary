package com.ddiary.mealai

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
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

class MealTextureTest {
    @Test
    fun schemaHasTextureWithTheFourCodesAndItIsRequired() {
        val schema = MealDraftSchema.responseSchema.jsonSchema
        val texture = """"texture": { "type": "string", "enum": ["liquid", "soft", "solid", "unknown"] }"""
        assertTrue(schema.contains(texture))
        val required = schema.substringAfter(""""total_grams",""").substringBefore("]")
        assertTrue(required.contains("\"texture\""), required)
        assertTrue(required.contains("\"sugars_per_unit_g\""), required)
        assertTrue(schema.contains(""""sugars_per_unit_g": { "type": ["number", "null"] }"""))
    }

    @Test
    fun eachTextureCodeMapsAndUnknownIsNull() = runTest {
        val expected = mapOf(
            "liquid" to MealTexture.LIQUID,
            "soft" to MealTexture.SOFT,
            "solid" to MealTexture.SOLID,
            "unknown" to null,
        )
        for ((code, texture) in expected) {
            val component = success(analyze(draft(texture = code))).draft.components.single()
            assertEquals(texture, component.texture, code)
        }
    }

    @Test
    fun aMissingTextureFieldMeansUnknown() = runTest {
        val raw = draft().replace(""", "texture": "unknown"""", "")
        assertTrue(!raw.contains("texture"), raw)
        assertNull(success(analyze(raw)).draft.components.single().texture)
    }

    @Test
    fun anInvalidTextureIsRejectedThroughTheRetryPath() = runTest {
        val fake = FakeLlmClient { LlmResponse(rawOutput = draft(texture = "crunchy")) }
        val result = MealVisionAnalyzer(fake).analyze(MealAnalysisInput(text = "crackers"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(3, fake.requests.size)
        val feedback = (fake.requests[1].messages.last() as LlmMessage.User).text.orEmpty()
        assertTrue(feedback.contains("Component[0] texture"), feedback)
    }

    @Test
    fun labelSugarsShareIsSugarsOverCarbsClampedAndNullWhenUnknown() = runTest {
        assertEquals(0.4, label(carbs = 0.5, sugars = "0.2") ?: -1.0, 1e-9)
        assertEquals(1.0, label(carbs = 0.5, sugars = "0.6"))
        assertNull(label(carbs = 0.5, sugars = "null"))
        assertNull(label(carbs = 0.0, sugars = "0.05"))
    }

    @Test
    fun mealModeIgnoresASugarsValue() = runTest {
        val component = success(analyze(draft(sugars = "5.0"))).draft.components.single()

        assertNull(component.sugarsShare)
    }

    @Test
    fun refinementKeepsTextureAndSendsItInThePreviousDraft() = runTest {
        val previous = listOf(
            MealComponent(
                name = "Crackers",
                naturalUnit = NaturalUnit.G,
                unitCount = 150.0,
                macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.1, fatGrams = 0.1),
                texture = MealTexture.SOLID,
                macroSource = MacroSource.LLM,
                sugarsShare = 0.25,
            ),
        )
        val fake = FakeLlmClient { LlmResponse(rawOutput = draft(texture = "solid", unitCount = 200.0)) }
        val result = MealVisionAnalyzer(fake).analyze(
            MealAnalysisInput(text = "crackers", previousDraft = previous, clarification = "it was 200 g, not 150"),
        )

        val component = success(result).draft.components.single()
        assertEquals(MealTexture.SOLID, component.texture)
        assertEquals(200.0, component.unitCount)
        val user = (fake.requests.single().messages.last() as LlmMessage.User).text.orEmpty()
        assertTrue(user.contains("texture solid"), user)
        assertTrue(user.contains("sugars share 0.25"), user)
    }

    @Test
    fun theEncodedDraftRoundTripsTextureAndSugarsShare() {
        val component = MealComponent(
            name = "Bar",
            naturalUnit = NaturalUnit.G,
            unitCount = 40.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.5, proteinGrams = 0.1, fatGrams = 0.1),
            texture = MealTexture.SOFT,
            macroSource = MacroSource.LABEL,
            sugarsShare = 0.4,
        )
        val json = MealDraftJson.encode(
            com.ddiary.domain.meal.MealDraft(name = "Bar", components = listOf(component), notes = ""),
            MealConfidence.HIGH,
        )

        assertTrue(MealDraftJson.encodeComponents(listOf(component)).contains("\"texture\":\"soft\""))
        val back = MealDraftValidator.parseAndValidate(json, MealAnalysisMode.LABEL)
        val read = assertIs<DraftValidationOutcome.Valid>(back).draft.components.single()
        assertEquals(MealTexture.SOFT, read.texture)
        assertEquals(0.4, read.sugarsShare ?: 0.0, 1e-9)
    }

    @Test
    fun theSystemPromptNamesTextureAndStaysFreeOfInput() = runTest {
        val fake = FakeLlmClient { LlmResponse(rawOutput = draft()) }
        MealVisionAnalyzer(fake).analyze(MealAnalysisInput(text = "SECRET-INPUT"))

        val system = (fake.requests.single().messages.first() as LlmMessage.System).content
        assertTrue(system.contains("texture"), system)
        assertTrue(!system.contains("SECRET-INPUT"))
    }

    private suspend fun analyze(raw: String, input: MealAnalysisInput = MealAnalysisInput(text = "food")) =
        MealVisionAnalyzer(FakeLlmClient { LlmResponse(rawOutput = raw) }).analyze(input)

    private fun success(result: MealAnalysisResult) = assertIs<MealAnalysisResult.Success>(result)

    private suspend fun label(carbs: Double, sugars: String): Double? {
        val photo = LlmImage(bytes = byteArrayOf(1, 2, 3), mimeType = "image/jpeg")
        val result = analyze(
            draft(unit = "g", carbs = carbs, sugars = sugars),
            MealAnalysisInput(photos = listOf(photo), mode = MealAnalysisMode.LABEL),
        )
        return success(result).draft.components.single().sugarsShare
    }

    private fun draft(
        texture: String = "unknown",
        sugars: String = "null",
        unit: String = "g",
        carbs: Double = 0.5,
        unitCount: Double = 100.0,
    ): String = """
        {"dish_name": "Food", "components": [
          {"name": "Food", "is_dish": false, "natural_unit": "$unit", "unit_count": $unitCount,
           "carbs_per_unit_g": $carbs, "protein_per_unit_g": 0.02,
           "fat_per_unit_g": 0.0, "total_grams": null, "texture": "$texture", "sugars_per_unit_g": $sugars}],
         "confidence": "medium", "notes": "ok"}
    """.trimIndent()
}
