package com.ddiary.forecast.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BacktestCliTest {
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
        val code = BacktestCli.run(args, { files[it] ?: throw java.io.FileNotFoundException() }, out)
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
}
