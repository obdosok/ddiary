package com.ddiary.mealai.cli

import java.util.Locale

internal data class DecisionRow(
    val caseId: String,
    val provider: DecisionProvider,
    val call: DecisionCall,
    val expected: Map<String, String>,
)

internal data class DecisionSummaryLine(
    val question: String,
    val provider: DecisionProvider,
    val cases: Int,
    val failedCalls: Int,
    /** Share of cases, per threshold of [DecisionReport.THRESHOLDS], whose expected value got that probability. */
    val accuracy: List<Double>,
    val meanLatencyMs: Double?,
    val meanInputTokens: Double?,
)

/** Rows and the per-question, per-provider summary of a `--decide` run; no money figures (T05.14). */
internal object DecisionReport {
    private const val THRESHOLD_LOW = 0.5
    private const val THRESHOLD_MID = 0.7
    private const val THRESHOLD_HIGH = 0.9
    private const val EPSILON = 1e-9
    val THRESHOLDS: List<Double> = listOf(THRESHOLD_LOW, THRESHOLD_MID, THRESHOLD_HIGH)

    fun renderRow(row: DecisionRow, questions: List<DecisionQuestion>): String {
        val head = "case=${row.caseId} provider=${row.provider.id}"
        return when (val call = row.call) {
            is DecisionCall.Failed -> "$head FAILED: ${call.reason} latency_ms=${call.latencyMs}"
            is DecisionCall.Answered -> {
                val byQuestion = call.answers.byQuestion
                val answers = questions.joinToString(" ") { "${it.name}=${renderAnswer(byQuestion[it.name])}" }
                "$head $answers latency_ms=${call.latencyMs} input_tokens=${call.answers.inputTokens ?: "n/a"}"
            }
        }
    }

    private fun renderAnswer(answer: DecisionAnswer?): String = when (answer) {
        is DecisionAnswer.YesNo -> fmt(answer.pTrue)
        is DecisionAnswer.Options -> "${answer.top}(${fmt(answer.probabilities[answer.top] ?: 0.0)})"
        DecisionAnswer.Refusal -> "refusal"
        null -> "missing"
    }

    fun summarize(rows: List<DecisionRow>, questions: List<DecisionQuestion>): List<DecisionSummaryLine> =
        questions.flatMap { question ->
            DecisionProvider.entries.mapNotNull { provider ->
                summarizeOne(question, provider, rows.filter { it.provider == provider })
            }
        }

    private fun summarizeOne(
        question: DecisionQuestion,
        provider: DecisionProvider,
        rows: List<DecisionRow>,
    ): DecisionSummaryLine? {
        val labelled = rows.filter { it.expected.containsKey(question.name) }
        val answered = rows.map { it.call }.filterIsInstance<DecisionCall.Answered>()
        val tokens = answered.mapNotNull { it.answers.inputTokens }
        return if (labelled.isEmpty()) {
            null
        } else {
            DecisionSummaryLine(
                question = question.name,
                provider = provider,
                cases = labelled.size,
                failedCalls = labelled.count { it.call !is DecisionCall.Answered },
                accuracy = THRESHOLDS.map { t ->
                    labelled.count { isRight(it, question.name, t) }.toDouble() / labelled.size
                },
                meanLatencyMs = answered.map { it.latencyMs }.average().takeIf { answered.isNotEmpty() },
                meanInputTokens = tokens.average().takeIf { tokens.isNotEmpty() },
            )
        }
    }

    /** Right: the call was answered and gave the expected value at least [threshold]; a refusal or failure is wrong. */
    private fun isRight(row: DecisionRow, question: String, threshold: Double): Boolean {
        val answers = (row.call as? DecisionCall.Answered)?.answers?.byQuestion
        val probability = row.expected[question]?.let { answers?.get(question)?.probabilityOf(it) }
        return probability != null && probability >= threshold - EPSILON
    }

    fun renderSummary(lines: List<DecisionSummaryLine>): List<String> {
        val thresholds = THRESHOLDS.joinToString(" | ") { "acc@${fmt(it)}" }
        val header = "question | provider | cases | failed | $thresholds | mean_latency_ms | mean_input_tokens"
        return listOf(header) + lines.map { line ->
            val accuracy = line.accuracy.joinToString(" | ") { fmt(it) }
            val latency = line.meanLatencyMs?.let(::fmt1) ?: "n/a"
            val tokens = line.meanInputTokens?.let(::fmt1) ?: "n/a"
            "${line.question} | ${line.provider.id} | ${line.cases} | ${line.failedCalls} | " +
                "$accuracy | $latency | $tokens"
        }
    }

    private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)
}
