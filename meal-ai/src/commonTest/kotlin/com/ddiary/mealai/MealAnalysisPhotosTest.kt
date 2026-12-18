package com.ddiary.mealai

import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MealAnalysisPhotosTest {
    private fun image(vararg bytes: Byte) = LlmImage(bytes = bytes, mimeType = "image/jpeg")

    @Test
    fun zeroOneAndThreePhotosAreAcceptedInCaptureOrder() = runTest {
        val json = """
            {"dish_name": "Egg", "components": [{"name": "Egg", "is_dish": false, "natural_unit": "piece",
            "unit_count": 1.0, "carbs_per_unit_g": 0.4, "protein_per_unit_g": 6.3, "fat_per_unit_g": 4.8,
            "total_grams": null}], "confidence": "high", "notes": "Standard portion."}
        """.trimIndent()
        for (count in listOf(0, 1, 3)) {
            val photos = List(count) { image(it.toByte()) }
            val fake = FakeLlmClient { LlmResponse(rawOutput = json) }
            val result = MealVisionAnalyzer(fake).analyze(MealAnalysisInput(text = "plate", photos = photos))

            assertIs<MealAnalysisResult.Success>(result)
            val request = fake.requests.single()
            val user = request.messages.filterIsInstance<LlmMessage.User>().single()
            assertEquals(photos, user.photos)
            assertTrue(user.text!!.isNotBlank())
            val system = (request.messages.first() as LlmMessage.System).content
            assertTrue(system.contains("When several photos are given, they show one meal"), system)
        }
    }

    @Test
    fun fourPhotosAreRejectedAtConstruction() {
        assertFailsWith<IllegalArgumentException> {
            MealAnalysisInput(photos = List(4) { image(it.toByte()) })
        }
    }

    @Test
    fun labelModeWithTwoPhotosIsRejectedAtConstruction() {
        assertFailsWith<IllegalArgumentException> {
            MealAnalysisInput(photos = listOf(image(1), image(2)), mode = MealAnalysisMode.LABEL)
        }
    }

    @Test
    fun inputKeepsItsOwnCopyOfThePhotoList() {
        val callerPhotos = mutableListOf(image(1), image(2), image(3))
        val input = MealAnalysisInput(photos = callerPhotos)

        callerPhotos.add(image(4))

        assertEquals(3, input.photos.size)
    }
}
