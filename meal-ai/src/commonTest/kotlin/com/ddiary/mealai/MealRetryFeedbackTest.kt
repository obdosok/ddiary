package com.ddiary.mealai

import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** T05.13, LLM01: the retry feedback is a user-role message, so it never repeats text from the rejected reply. */
class MealRetryFeedbackTest {
    private val marker = "ZQXMARK"

    private fun reply(
        name: String = "Egg",
        unit: String = "piece",
        count: String = "1.0",
        extra: String = "",
    ): String = """
        {"dish_name": "Egg", "components": [{"name": "$name", "is_dish": false, "natural_unit": "$unit",
        "unit_count": $count, "carbs_per_unit_g": 0.4, "protein_per_unit_g": 0.1, "fat_per_unit_g": 0.1,
        "total_grams": null}], "confidence": "high", "notes": "ok"$extra}
    """.trimIndent()

    @Test
    fun retryMessageAndFinalReasonNameNoTextFromTheRejectedReply() = runTest {
        val rejected = listOf(
            reply(unit = "${marker}unit"),
            reply(name = "${marker}name http://evil.example"),
            reply(name = "${marker}name", count = "0.0"),
            reply(name = "${marker}name", count = "1e999"),
            reply(extra = ", \"${marker}key\": 1"),
            reply(name = "${marker}name", unit = ""),
        )
        for (raw in rejected) {
            val fake = FakeLlmClient { LlmResponse(rawOutput = raw) }

            val result = MealVisionAnalyzer(client = fake).analyze(MealAnalysisInput(text = "meal"))

            assertEquals(3, fake.requests.size, raw)
            val feedback = fake.requests[1].messages.filterIsInstance<LlmMessage.User>().last().text.orEmpty()
            assertTrue(feedback.contains("failed validation"), feedback)
            assertFalse(feedback.contains(marker), feedback)
            val failure = assertIs<MealAnalysisResult.Failure>(result)
            assertFalse(assertIs<MealAiError.ContractViolation>(failure.error).reason.contains(marker))
        }
    }
}
