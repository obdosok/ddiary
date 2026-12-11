package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class AppLocaleTest {

    @Test
    fun explicitTrimsAndStoresValidLanguageTag() {
        val en = AppLocale.Explicit("en")
        val ru = AppLocale.Explicit("  ru-RU  ")

        assertEquals("en", en.languageTag)
        assertEquals("ru-RU", ru.languageTag)
    }

    @Test
    fun explicitRejectsBlankLanguageTag() {
        assertFailsWith<IllegalArgumentException> { AppLocale.Explicit("") }
        assertFailsWith<IllegalArgumentException> { AppLocale.Explicit("   ") }
    }

    @Test
    fun systemDefaultAndExplicitAreDistinct() {
        val system: AppLocale = AppLocale.SystemDefault
        val explicit: AppLocale = AppLocale.Explicit("en")

        assertNotEquals(system, explicit)
        assertEquals(AppLocale.SystemDefault, system)
    }
}
