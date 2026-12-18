package com.ddiary.mealai

import com.ddiary.llm.LlmResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** T05.13, LLM05: names and notes are plain text; every rejected kind is retried, then a typed error. */
class MealOutputHandlingTest {

    @Test
    fun controlAndBidiCharactersAreStrippedFromNameComponentAndNotes() = runTest {
        val raw = draftJson(
            dish = "Pa\\u0007sta\u202E\u200B",
            component = "Sa\\u0000uce\u2066",
            notes = "Line\\none\u202Dtwo",
        )

        val success = assertIs<MealAnalysisResult.Success>(analyze(raw).result)

        assertEquals("Pasta", success.draft.name)
        assertEquals("Sauce", success.draft.components.single().name)
        assertEquals("Line onetwo", success.draft.notes)
    }

    @Test
    fun russianTextPassesAndSurrogatePairsStayWhole() = runTest {
        val raw = draftJson(dish = "Борщ со сметаной 🍲", component = "Сметана 🥄", notes = "Порция 300 г, e.g. дом.")

        val success = assertIs<MealAnalysisResult.Success>(analyze(raw).result)

        assertEquals("Борщ со сметаной 🍲", success.draft.name)
        assertEquals("Сметана 🥄", success.draft.components.single().name)
    }

    @Test
    fun hiddenCharactersCannotHideDosingAdvice() = runTest {
        val outcome = analyze(draftJson(dish = "Pasta", notes = "Take insu\u200Blin before eating")).result

        assertIs<MealAiError.DosingAdviceRejected>(assertIs<MealAnalysisResult.Failure>(outcome).error)
    }

    @Test
    fun everyNonPlainKindInEveryFieldIsRetriedThenContractViolation() = runTest {
        val bad = listOf(
            "see http://evil.example", "see https://evil.example/x", "visit www.evil.example",
            "mail me@evil.example", "<b>bold</b>", "<script>x</script>", "</div>", "<!-- c -->",
            "[click](javascript:x)", "```code```", "~~~code~~~",
            "смотри https://зло.рф", "пиши мне@зло.рф", "<тег>",
        )
        for (value in bad) {
            for (raw in listOf(
                draftJson(dish = value),
                draftJson(component = value),
                draftJson(notes = value),
            )) {
                val run = analyze(raw)
                val failure = assertIs<MealAnalysisResult.Failure>(run.result, value)
                assertIs<MealAiError.ContractViolation>(failure.error, value)
                assertEquals(3, run.calls, value)
            }
        }
    }

    @Test
    fun harmlessLookalikesAreAccepted() = runTest {
        val raw = draftJson(
            dish = "Soup (hot) 5 < 6 @ home",
            component = "Mac & cheese",
            notes = "Approx. 1.5 cups; e.g. bowl",
        )

        assertIs<MealAnalysisResult.Success>(analyze(raw).result)
    }

    @Test
    fun rejectionFeedbackNamesTheFieldButNotTheOffendingText() = runTest {
        val run = analyze(draftJson(notes = "go to https://evil.example"))

        val retry = run.events.filterIsInstance<MealAnalysisEvent.ValidationRetry>().first()
        assertTrue(retry.reason.contains("notes") && !retry.reason.contains("evil"))
    }

    private class Run(val result: MealAnalysisResult, val calls: Int, val events: List<MealAnalysisEvent>)

    private suspend fun analyze(raw: String): Run {
        val fake = FakeLlmClient { LlmResponse(rawOutput = raw) }
        val events = mutableListOf<MealAnalysisEvent>()
        MealVisionAnalyzer(fake).analyzeStream(MealAnalysisInput(text = "pasta")).collect { events += it }
        val result = (events.last() as MealAnalysisEvent.Completed).result
        return Run(result, fake.requests.size, events)
    }

    private fun draftJson(
        dish: String = "Pasta",
        component: String = "Pasta",
        notes: String = "Standard portion.",
    ): String =
        """{"dish_name": "$dish", "components": [{"name": "$component", "is_dish": false, "natural_unit": "piece",
        "unit_count": 1.0, "carbs_per_unit_g": 0.4, "protein_per_unit_g": 0.1, "fat_per_unit_g": 0.1,
        "total_grams": null}], "confidence": "high", "notes": "$notes"}"""
}
