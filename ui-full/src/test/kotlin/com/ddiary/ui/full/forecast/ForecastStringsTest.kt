package com.ddiary.ui.full.forecast

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ForecastStringsTest {
    private val forecastStrings: Map<String, String> = File("src/main/res/values/strings.xml").readText()
        .let { Regex("""<string name="(full_forecast_[a-z_]+)">([^<]*)</string>""").findAll(it) }
        .associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun theForecastStringsWereFound() {
        assertTrue(forecastStrings.size >= EXPECTED_STRING_COUNT, "found ${forecastStrings.keys}")
    }

    @Test
    fun noForecastStringHasADoseTimingOrBestWord() {
        val banned = listOf("dose", "take", "inject", "best", "recommended")
        val hits = forecastStrings.filter { (_, text) -> banned.any { text.contains(it, ignoreCase = true) } }

        assertEquals(emptyMap(), hits)
    }

    @Test
    fun theCaptionKeepsTheApprovedWording() {
        assertEquals(
            "Forecast · model %1\$s v%2\$d · a picture, not advice",
            forecastStrings.getValue("full_forecast_caption"),
        )
    }

    @Test
    fun theForecastStringsAreEnglishOnly() {
        assertTrue(forecastStrings.values.none { text -> text.any { it in '\u0400'..'\u04FF' } })
    }

    private companion object {
        const val EXPECTED_STRING_COUNT = 13
    }
}
