package com.ddiary.ui.full.dextrose

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DextroseWeightTest {
    @Test
    fun acceptsTheRangeWithOneDecimalAndEitherMark() {
        assertEquals(0.5, parseTabletGrams("0.5"))
        assertEquals(20.0, parseTabletGrams("20"))
        assertEquals(4.5, parseTabletGrams(" 4,5 "))
        assertEquals(4.0, parseTabletGrams("4"))
    }

    @Test
    fun rejectsEmptyOutOfRangeAndTooPrecise() {
        listOf("", "0.4", "20.1", "21", "0", "-3", "4.55", "abc", "4..5", "1e1", "04.").forEach {
            assertNull(parseTabletGrams(it), it)
        }
    }

    @Test
    fun formatsWholeGramsWithoutDecimalAndOthersWithOne() {
        assertEquals("4", formatGrams(4.0, Locale.US))
        assertEquals("12", formatGrams(12.0, Locale.US))
        assertEquals("4.5", formatGrams(4.5, Locale.US))
        assertEquals("4,5", formatGrams(4.5, Locale.forLanguageTag("ru")))
        assertEquals("13.5", formatGrams(4.5 * 3, Locale.US))
    }
}
