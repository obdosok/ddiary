package com.ddiary.ui.format

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class GramsFormatterTest {
    private val formatter = GramsFormatter(Locale.forLanguageTag("ru"))

    @Test
    fun aComputedSumIsShownInWholeGrams() {
        assertEquals("27", formatter.format(27.059999999999995))
        assertEquals("194", formatter.format(194.29))
    }

    @Test
    fun halfAGramRoundsUp() {
        assertEquals("13", formatter.format(12.5))
        assertEquals("0", formatter.format(0.4))
    }

    @Test
    fun aPortionFactorKeepsItsFraction() {
        assertEquals("1,5", formatter.formatFactor(1.5))
        assertEquals("0,75", formatter.formatFactor(0.75))
        assertEquals("2", formatter.formatFactor(2.0))
    }
}
