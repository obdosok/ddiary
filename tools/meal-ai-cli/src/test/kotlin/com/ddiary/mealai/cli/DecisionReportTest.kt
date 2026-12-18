package com.ddiary.mealai.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DecisionReportTest {
    private val questions = DecisionFixtures.miniQuestions.take(2)

    private fun answered(pFood: Double, kind: DecisionAnswer, latency: Long, tokens: Long?) = DecisionCall.Answered(
        DecisionAnswers(mapOf("is_food" to DecisionAnswer.YesNo(pFood), "kind" to kind), tokens),
        latency,
    )

    private fun plate(p: Double) = DecisionAnswer.Options("plate", mapOf("plate" to p, "package" to 1.0 - p))

    private fun row(id: String, call: DecisionCall, food: String, kind: String) =
        DecisionRow(id, DecisionProvider.OPENAI, call, mapOf("is_food" to food, "kind" to kind))

    private val refused =
        DecisionCall.Answered(DecisionAnswers(mapOf("is_food" to DecisionAnswer.Refusal), 300), 400)

    private val rows = listOf(
        row("a", answered(0.95, plate(0.95), 100, 200), "true", "plate"),
        row("b", answered(0.75, plate(0.60), 300, 400), "true", "plate"),
        row("c", answered(0.30, plate(0.95), 200, null), "false", "package"),
        row("d", DecisionCall.Failed("http 500", 50), "true", "plate"),
        row("e", refused, "true", "plate"),
    )

    @Test
    fun accuracyCountsTheProbabilityOfTheExpectedValueAtEachThreshold() {
        val summary = DecisionReport.summarize(rows, questions).associateBy { it.question }
        val food = summary.getValue("is_food")

        assertEquals(5, food.cases)
        assertEquals(1, food.failedCalls)
        // a: 0.95, b: 0.75, c: expected false so 1 - 0.30 = 0.70, d failed, e refused.
        assertEquals(listOf(3.0 / 5, 3.0 / 5, 1.0 / 5), food.accuracy)
        // kind: a 0.95, b 0.60, c expects package but plate got 0.95 so package has 0.05; d and e count as wrong.
        assertEquals(listOf(2.0 / 5, 1.0 / 5, 1.0 / 5), summary.getValue("kind").accuracy)
    }

    @Test
    fun failedCallsAreCountedOverTheLabelledCasesOnly() {
        val unlabelledFailure =
            DecisionRow("u", DecisionProvider.OPENAI, DecisionCall.Failed("http 500", 50), emptyMap())

        val food = DecisionReport.summarize(rows + unlabelledFailure, questions).first { it.question == "is_food" }

        assertEquals(5, food.cases)
        assertEquals(1, food.failedCalls)
    }

    @Test
    fun latencyAndTokensAverageOverAnsweredCallsOnly() {
        val line = DecisionReport.summarize(rows, questions).first()

        assertEquals((100 + 300 + 200 + 400) / 4.0, line.meanLatencyMs)
        assertEquals((200 + 400 + 300) / 3.0, line.meanInputTokens)
    }

    @Test
    fun questionsWithoutLabelsAndProvidersWithoutRowsAreSkipped() {
        val unlabelled = rows.map { it.copy(expected = emptyMap()) }
        assertTrue(DecisionReport.summarize(unlabelled, questions).isEmpty())
        assertTrue(DecisionReport.summarize(rows, questions).none { it.provider == DecisionProvider.GEMINI })
        assertNull(DecisionReport.summarize(listOf(rows[3]), questions).first().meanLatencyMs)
    }

    @Test
    fun thresholdComparisonToleratesFloatingPointNoise() {
        val line = DecisionReport.summarize(
            listOf(row("x", answered(0.1, plate(0.9), 1, 1), "false", "plate")),
            questions,
        ).first()

        assertEquals(listOf(1.0, 1.0, 1.0), line.accuracy)
    }

    @Test
    fun rendersRowsAndASummaryWithoutMoneyFigures() {
        val lines = DecisionReport.renderSummary(DecisionReport.summarize(rows, questions))
        assertEquals(
            "question | provider | cases | failed | acc@0.50 | acc@0.70 | acc@0.90 | " +
                "mean_latency_ms | mean_input_tokens",
            lines.first(),
        )
        assertEquals("is_food | openai | 5 | 1 | 0.60 | 0.60 | 0.20 | 250.0 | 300.0", lines[1])

        assertEquals(
            "case=a provider=openai is_food=0.95 kind=plate(0.95) latency_ms=100 input_tokens=200",
            DecisionReport.renderRow(rows[0], questions),
        )
        val failed = DecisionReport.renderRow(rows[3], questions)
        assertEquals("case=d provider=openai FAILED: http 500 latency_ms=50", failed)
        assertTrue(DecisionReport.renderRow(rows[4], questions).contains("is_food=refusal kind=missing"))
        assertTrue(lines.none { it.contains("$") || it.contains("usd", ignoreCase = true) })
    }
}
