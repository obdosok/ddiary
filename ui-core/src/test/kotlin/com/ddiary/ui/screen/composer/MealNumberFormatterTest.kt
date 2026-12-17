package com.ddiary.ui.screen.composer

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class MealNumberFormatterTest {
    @Test
    fun formatsAndParsesCommaDecimalNumbersInARussianLocale() {
        val formatter = MealNumberFormatter(Locale.forLanguageTag("ru"))

        assertEquals("1,5", formatter.formatCount(1.5))
        assertEquals("2,35", formatter.formatCount(2.345))
        assertEquals("12,5", formatter.formatMacro(12.5))
        assertEquals("45", formatter.formatWhole(44.6))
        assertEquals("0", formatter.formatWhole(0.0))
        assertEquals(1.5, parseMealNumber("1,5"))
        assertEquals(2.25, parseMealNumber(" 2,25 "))
        assertEquals(1.5, parseMealNumber(formatter.formatCount(1.5)))
    }
}
