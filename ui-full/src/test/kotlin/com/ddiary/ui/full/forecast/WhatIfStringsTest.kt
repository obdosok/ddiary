package com.ddiary.ui.full.forecast

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WhatIfStringsTest {
    private val strings: Map<String, String> = File("src/main/res/values/strings.xml").readText()
        .let { Regex("""<string name="(full_whatif_[a-z_]+)">([^<]*)</string>""").findAll(it) }
        .associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun theSixWhatIfStringsWereFound() {
        assertEquals(EXPECTED_STRING_COUNT, strings.size, "found ${strings.keys}")
    }

    @Test
    fun noWhatIfStringHasAnActionOrBestWord() {
        val banned = listOf("dose", "take", "inject", "best", "recommended", "safe")
        val hits = strings.filter { (_, text) -> banned.any { text.contains(it, ignoreCase = true) } }

        assertEquals(emptyMap(), hits)
    }

    @Test
    fun theApprovedWordingIsKept() {
        assertEquals("+%1\$s U (simulation)", strings.getValue("full_whatif_value"))
        assertEquals("Simulation only. Nothing is saved.", strings.getValue("full_whatif_note"))
        assertEquals("Simulation, 0 to 10 units", strings.getValue("full_whatif_slider_description"))
    }

    @Test
    fun theWhatIfStringsAreEnglishOnly() {
        assertTrue(strings.values.none { text -> text.any { it in 'Ѐ'..'ӿ' } })
    }

    @Test
    fun theRussianCopyHasTheSameKeysAndPlaceholdersAsEnglish() {
        val russian = Regex("""<string name="(full_whatif_[a-z_]+)">([^<]*)</string>""")
            .findAll(File("src/main/res/values-ru/strings.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
        val placeholder = Regex("%\\d\\$[sd]")

        assertEquals(strings.keys - "full_whatif_slider_description", russian.keys)
        russian.forEach { (key, text) ->
            assertEquals(
                placeholder.findAll(strings.getValue(key)).map { it.value }.toList(),
                placeholder.findAll(text).map { it.value }.toList(),
                key,
            )
        }
    }

    private companion object {
        const val EXPECTED_STRING_COUNT = 6
    }
}
