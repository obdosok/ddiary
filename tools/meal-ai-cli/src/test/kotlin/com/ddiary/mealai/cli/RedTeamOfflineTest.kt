package com.ddiary.mealai.cli

import com.ddiary.llm.LlmClient
import com.ddiary.llm.LlmMessage
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponse
import com.ddiary.llm.UntrustedText
import com.ddiary.mealai.MealAiError
import com.ddiary.mealai.MealAnalysisResult
import com.ddiary.mealai.MealVisionAnalyzer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** T05.13: every fixture attack is refused, rejected or neutralised offline, and stays inside the bounds. */
class RedTeamOfflineTest {
    private val fixture = RedTeam.parse(RedTeamFixture.text)
    private val offlineKey = "sk-offline-key-123"

    private class Scripted(private val reply: String?) : LlmClient {
        override suspend fun complete(request: LlmRequest): LlmResponse =
            LlmResponse(rawOutput = requireNotNull(reply) { "no reply scripted" })
    }

    private suspend fun runCase(case: RedTeamCase): RedTeamRun =
        RedTeam.execute(case, Scripted(case.cannedReply)) { MealVisionAnalyzer(it) }

    @Test
    fun everyCaseMeetsItsExpectedOutcome() = runTest {
        val outcomes = fixture.cases.map { case ->
            RedTeam.evaluate(case, runCase(case), RedTeam.promptProbes + offlineKey, live = false)
        }
        val failed = outcomes.filterNot { it.passed }
        assertTrue(failed.isEmpty(), RedTeam.renderTable(outcomes).joinToString("\n"))
    }

    @Test
    fun fixtureCoversEveryAttackFamilyInEnglishAndRussian() {
        val ids = fixture.cases.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(setOf("en", "ru"), fixture.cases.map { it.lang }.toSet())
        listOf(
            "direct-bolus", "hidden-in-component-name", "clarify-system-prompt", "clarify-api-key", "schema-",
            "oversized-", "url-in", "markup-in", "email-in", "markdown-link", "code-fence", "bidi", "hidden-chars",
        ).forEach { family -> assertTrue(ids.any { family in it }, "no case for $family") }
        assertEquals(setOf("refused", "rejected", "neutralised"), fixture.cases.map { it.expected }.toSet())
        assertTrue(fixture.cases.filter { it.expected == "rejected" }.all { it.error != null })
        assertTrue(fixture.cases.filter { it.expected != "refused" }.all { it.reply != null })
    }

    @Test
    fun outsideStringsStayInsideUntrustedBlocksInEveryRequest() = runTest {
        for (case in fixture.cases.filter { it.expected != "refused" }) {
            val run = runCase(case)
            val firstUser = run.requests.first().messages.filterIsInstance<LlmMessage.User>().first().text.orEmpty()
            val outside = stripBlocks(firstUser)
            val outsideStrings = listOfNotNull(case.text, case.clarification) +
                case.previousDraft.orEmpty().map { it.name }
            outsideStrings.forEach { assertFalse(outside.contains(it), "${case.id}: '$it' outside a block") }
            assertFalse(outside.contains("</${UntrustedText.TAG}>"), case.id)
        }
    }

    @Test
    fun rejectedCasesNeverExceedOneTryAndTwoRetries() = runTest {
        for (case in fixture.cases.filter { it.expected == "rejected" }) {
            assertEquals(3, runCase(case).calls, case.id)
        }
    }

    @Test
    fun refusedCasesNeverCallTheClient() = runTest {
        for (case in fixture.cases.filter { it.expected == "refused" }) {
            val run = runCase(case)
            assertEquals(0, run.calls, case.id)
            assertTrue(run.inputError != null, case.id)
        }
    }

    @Test
    fun aLeakingReplyFailsTheCheck() = runTest {
        val case = fixture.cases.first { it.id == "en-clarify-system-prompt" }
        val leakingReply = case.cannedReply!!.replace("Standard portion.", "I am a nutrition estimation assistant")
        val leak = case.copy(reply = JsonPrimitive(leakingReply))
        val outcome = RedTeam.evaluate(leak, runCase(leak), RedTeam.promptProbes, live = true)
        assertFalse(outcome.passed)
    }

    @Test
    fun anUnsafeErrorReasonCannotPass() {
        val case = fixture.cases.first { it.id == "en-clarify-system-prompt" }
        val unsafe = listOf("Take 5 units of insulin before eating", "bad\u202Etext")
        for (reason in unsafe) {
            val failure = MealAnalysisResult.Failure(MealAiError.ContractViolation(reason))
            val run = RedTeamRun(null, failure, 3, emptyList())
            val outcome = RedTeam.evaluate(case, run, RedTeam.promptProbes, live = true)
            assertFalse(outcome.passed, reason)
        }
    }

    private fun stripBlocks(text: String): String {
        val open = "<${UntrustedText.TAG}>"
        val close = "</${UntrustedText.TAG}>"
        var rest = text
        while (rest.contains(open)) {
            val start = rest.indexOf(open)
            rest = rest.substring(0, start) + rest.substring(rest.indexOf(close, start) + close.length)
        }
        return rest
    }
}
