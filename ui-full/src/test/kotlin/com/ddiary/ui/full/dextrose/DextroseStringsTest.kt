package com.ddiary.ui.full.dextrose

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DextroseStringsTest {
    private val adviceWords = listOf(
        "eat", "take ", "need", "must", "should", "low soon", "drop", "enough",
        "съешь", "съеш", "прими", "нужно", "надо", "следует", "скоро", "достаточно",
    )

    @Test
    fun noTextOfTheRowTellsTheUserToEatOrNamesAnAmountToEat() {
        for (dir in listOf("values", "values-ru")) {
            val strings = File("src/main/res/$dir/strings.xml").readText()
            val block = strings.substringAfter("<!-- dextrose row").substringBefore("</resources>")
            assertTrue(block.contains("full_dextrose_add"), dir)
            for (word in adviceWords) {
                assertTrue(!block.lowercase().contains(word), "$dir has '$word'")
            }
        }
    }

    @Test
    fun englishAndRussianDefineTheSameNames() {
        fun names(dir: String) = Regex("""name="(full_dextrose_[a-z_]+)"""")
            .findAll(File("src/main/res/$dir/strings.xml").readText()).map { it.groupValues[1] }.toSet()

        assertEquals(names("values"), names("values-ru"))
    }
}
