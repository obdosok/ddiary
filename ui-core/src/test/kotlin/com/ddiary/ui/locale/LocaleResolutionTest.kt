package com.ddiary.ui.locale

import com.ddiary.common.AppLocale
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class LocaleResolutionTest {
    @Test
    fun systemDefaultFollowsTheSystemLocale() {
        assertEquals(Locale.GERMAN, resolveLocale(AppLocale.SystemDefault, Locale.GERMAN))
        assertEquals(Locale.forLanguageTag("ru"), resolveLocale(AppLocale.SystemDefault, Locale.forLanguageTag("ru")))
    }

    @Test
    fun anExplicitSupportedTagWinsOverTheSystemLocale() {
        assertEquals(Locale.ENGLISH, resolveLocale(AppLocale.Explicit("en"), Locale.GERMAN))
        assertEquals(Locale.forLanguageTag("ru"), resolveLocale(AppLocale.Explicit("ru"), Locale.GERMAN))
        assertEquals(Locale.forLanguageTag("ru-RU"), resolveLocale(AppLocale.Explicit("ru-RU"), Locale.GERMAN))
    }

    @Test
    fun anUnsupportedOrMalformedTagFallsBackToTheSystemLocale() {
        assertEquals(Locale.GERMAN, resolveLocale(AppLocale.Explicit("de"), Locale.GERMAN))
        assertEquals(Locale.GERMAN, resolveLocale(AppLocale.Explicit("!!!"), Locale.GERMAN))
    }

    @Test
    fun fallsBackToEnglishOnlyWhenTheSystemLocaleHasNoLanguage() {
        assertEquals(Locale.ENGLISH, resolveLocale(AppLocale.Explicit("de"), Locale.ROOT))
    }
}
