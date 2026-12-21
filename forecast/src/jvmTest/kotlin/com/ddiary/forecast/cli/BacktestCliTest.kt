package com.ddiary.forecast.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

private const val TIMEOUT_SECONDS = 120L

class BacktestCliTest {
    private val curveFlags = arrayOf("--insulin-peak-min", "60", "--insulin-duration-min", "240")

    private val days = 6

    private fun files(readings: String = SyntheticDiary.readings(days)): Map<String, String> = mapOf(
        "dir/readings.csv" to readings,
        "dir/meals.csv" to SyntheticDiary.meals(days),
        "dir/insulin.csv" to SyntheticDiary.insulin(days),
    )

    private val baseArgs = arrayOf(
        "--readings", "dir/readings.csv", "--meals", "dir/meals.csv", "--insulin", "dir/insulin.csv",
        "--isf", "50", "--carb-factor", "4", "--test-days", "2",
    )

    private fun run(args: Array<String>, files: Map<String, String>): Pair<Int, String> {
        val out = StringBuilder()
        val code = CompletableFuture
            .supplyAsync { BacktestCli.run(args, { files[it] ?: throw java.io.FileNotFoundException() }, out) }
            .get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        return code to out.toString()
    }

    @Test
    fun endToEndRunPrintsEverySection() {
        val (code, text) = run(baseArgs, files())
        assertEquals(0, code, text)
        listOf(
            "Cases: built", "Days: train", "== Test set, population band", "[ALL]", "[SLOW]", "[FAST]", "[NO_MEAL]",
            "30 min: n=", "baselineRmse=", "betterThanBaseline=", "bandCoverage=", "Predictive low, bound 70",
            "Events ", "false alerts", "Meets release gate:", "== Personal band from the train set",
            "band-personal v1", "== Test set, personal band (out of sample)",
        ).forEach { assertTrue(it in text, "missing '$it' in:\n$text") }
    }

    @Test
    fun outputHoldsNoValueOfTheInput() {
        val (_, text) = run(baseArgs, files())
        val tokens = Regex("[A-Za-z0-9]+").findAll(text).map { it.value }.toSet()
        for (value in listOf("1700000123456", "4.13", "novorapid", "dir", "csv")) {
            assertTrue(value !in text, "'$value' found in:\n$text")
        }
        for (value in listOf("1837", "1129", "1241")) {
            assertTrue(value !in tokens, "'$value' is a token in:\n$text")
        }
        val timeDigits = SyntheticDiary.readings(days).lines().drop(1).map { it.substringBefore(',') }
        assertTrue(timeDigits.none { it in text })
        assertTrue(tokens.none { token -> token.length >= 10 && token.all { it.isDigit() } })
    }

    @Test
    fun malformedFileFailsWithNameAndLineOnly() {
        val broken = SyntheticDiary.readings(1).lines().toMutableList().also { it[7] = "1700000999999,oops173" }
        val (code, text) = run(baseArgs, files(broken.joinToString("\n")))
        assertEquals(1, code)
        assertEquals("Error: readings.csv line 8: column 2 is not a number\n", text)
    }

    @Test
    fun missingRequiredFlagPrintsUsageWithoutTheValue() {
        val (code, text) = run(arrayOf("--readings", "secret-path.csv"), files())
        assertEquals(1, code)
        assertTrue("--meals is required" in text && "Usage:" in text && "secret-path" !in text, text)
        val (badCode, badText) = run(baseArgs + arrayOf("--low", "abc"), files())
        assertEquals(1, badCode)
        assertTrue("--low must be a positive number" in badText && "abc" !in badText, badText)
    }

    @Test
    fun unreadableFileFailsWithItsName() {
        val (code, text) = run(baseArgs, emptyMap())
        assertEquals(1, code)
        assertTrue(text.startsWith("Error: readings.csv: cannot be read"), text)
    }

    @Test
    fun withoutCurveFlagsTheReportIsTheOldReportBehindTheHeader() {
        val (code, text) = run(baseArgs, files())
        assertEquals(0, code, text)
        val header = "Model: insulin curve default, sensitivity 50.0, carbohydrate factor 4.0\n"
        assertEquals(header + GOLDEN_REPORT_BODY, text)
    }

    @Test
    fun headerListsCurveSensitivityAndCarbohydrateFactor() {
        val (code, text) = run(baseArgs + curveFlags, files())
        assertEquals(0, code, text)
        val first = text.lines().first()
        val expected = "Model: insulin curve peak 60 min, duration 240 min, sensitivity 50.0, carbohydrate factor 4.0"
        assertEquals(expected, first)
    }

    @Test
    fun aShorterCurveChangesWhatTheRunScores() {
        val (_, byDefault) = run(baseArgs, files())
        val (code, shorter) = run(baseArgs + curveFlags, files())
        assertEquals(0, code, shorter)
        assertNotEquals(byDefault.lines().drop(1), shorter.lines().drop(1))
    }

    @Test
    fun invalidCurveFlagsAreRejectedWithTheUsageText() {
        val invalid = listOf(
            arrayOf("--insulin-peak-min", "60"),
            arrayOf("--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "120", "--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "150", "--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "60.5", "--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "60", "--insulin-duration-min", "abc"),
            arrayOf("--insulin-peak-min", "0", "--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "-60", "--insulin-duration-min", "240"),
            arrayOf("--insulin-peak-min", "60", "--insulin-duration-min", "0"),
        )
        for (flags in invalid) {
            val (code, text) = run(baseArgs + flags, files())
            assertEquals(1, code, flags.joinToString(" "))
            assertTrue(text.startsWith("Error: --insulin-") && "Usage:" in text, text)
        }
    }
}
