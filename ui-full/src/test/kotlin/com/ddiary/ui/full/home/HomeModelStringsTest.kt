package com.ddiary.ui.full.home

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Home IOB strings never advise on a dose or its timing (UI spec 0019 section 9, T10.62). */
class HomeModelStringsTest {
    private val names = listOf(
        "full_tir_below",
        "home_tile_iob",
        "home_tile_iob_content_description",
        "home_tile_iob_curve_default",
        "home_tile_iob_curve_manual",
        "home_tile_model_no_data",
        "home_tile_cob",
        "home_tile_cob_content_description",
        "home_model_popup_title",
        "home_model_popup_cob",
        "home_model_popup_iob",
        "home_model_popup_curve_default",
        "home_model_popup_curve_manual",
        "home_model_popup_close",
    )

    private val banned = listOf(
        "wait", "enough", "cover", "safe", "stack", "correction", "before injecting", "can inject",
        "ждать", "ждите", "подожд", "достаточно", "покры", "безопасн", "стек", "наложен", "коррекц",
        "перед уколом", "можно колоть",
    )

    private fun values(path: String): Map<String, String> {
        val text = File(path).readText()
        val entry = Regex("""<string name="([^"]+)">(.*?)</string>""")
        return entry.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test
    fun noNewStringContainsABannedWordInEnglishOrRussian() {
        for (path in listOf("src/main/res/values/strings.xml", "src/main/res/values-ru/strings.xml")) {
            val all = values(path)
            for (name in names) {
                val value = checkNotNull(all[name]) { "$name is missing in $path" }.lowercase()
                banned.filter { it in value }.also { assertTrue(it.isEmpty(), "$name in $path has $it") }
            }
        }
    }

    @Test
    fun theIobOnlyPopupTitleIsGone() {
        for (path in listOf("src/main/res/values/strings.xml", "src/main/res/values-ru/strings.xml")) {
            assertEquals(false, "home_model_popup_title_iob" in values(path).keys, path)
        }
    }

    @Test
    fun noCobTileStringNamesASpeedClass() {
        for (path in listOf("src/main/res/values/strings.xml", "src/main/res/values-ru/strings.xml")) {
            val all = values(path)
            for (name in names.filter { it.startsWith("home_tile_cob") }) {
                val value = checkNotNull(all[name]).lowercase()
                listOf("slow", "fast", "медлен", "быстр").forEach {
                    assertTrue(it !in value, "$name in $path has $it")
                }
            }
        }
    }
}
