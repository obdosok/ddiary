package com.ddiary.mealai

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** T05.13, LLM01 and LLM10: oversized input is refused at construction, so no call can follow. */
class MealInputBoundsTest {
    private val previous = listOf(MealComponent("Pasta", NaturalUnit.G, 100.0, Macronutrients(0.3, 0.05, 0.01)))

    @Test
    fun boundsAreFiveHundredForTextAndThreeHundredForClarification() {
        assertEquals(500, MealAnalysisInput.MAX_TEXT_LENGTH)
        assertEquals(300, MealAnalysisInput.MAX_CLARIFICATION_LENGTH)
    }

    @Test
    fun textAtTheLimitIsAcceptedAndOneOverIsRefused() {
        assertEquals(500, MealAnalysisInput(text = "a".repeat(500)).text?.length)
        val ex = assertFailsWith<IllegalArgumentException> { MealAnalysisInput(text = "a".repeat(501)) }
        assertTrue(ex.message.orEmpty().contains("500"))
    }

    @Test
    fun clarificationAtTheLimitIsAcceptedAndOneOverIsRefused() {
        val ok = MealAnalysisInput(text = "x", previousDraft = previous, clarification = "я".repeat(300))
        assertEquals(300, ok.clarification?.length)
        val ex = assertFailsWith<IllegalArgumentException> {
            MealAnalysisInput(text = "x", previousDraft = previous, clarification = "я".repeat(301))
        }
        assertTrue(ex.message.orEmpty().contains("300"))
    }

    @Test
    fun jpegPhotosBecomeImagesAndBlankTextIsDropped() {
        val input = MealAnalysisInput.withJpegPhotos("  ", listOf(byteArrayOf(1, 2), byteArrayOf(3)))
        assertEquals(null, input.text)
        assertEquals(listOf(2, 1), input.photos.map { it.bytes.size })
        assertEquals("image/jpeg", input.photos.first().mimeType)
        assertFailsWith<IllegalArgumentException> { MealAnalysisInput.withJpegPhotos(null, emptyList()) }
        assertFailsWith<IllegalArgumentException> {
            MealAnalysisInput.withJpegPhotos(null, List(MealAnalysisInput.MAX_PHOTOS + 1) { byteArrayOf(1) })
        }
    }
}
