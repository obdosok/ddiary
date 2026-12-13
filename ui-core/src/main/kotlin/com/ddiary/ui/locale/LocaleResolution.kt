package com.ddiary.ui.locale

import com.ddiary.common.AppLocale
import java.util.Locale

private val SUPPORTED_LANGUAGES = setOf("en", "ru")

/**
 * Resolves the locale used for formatting and, later, resource selection (docs/specs/0006-ui-core.md).
 *
 * EP01 ships `en` and `ru`. A malformed or unsupported explicit tag falls back to the system
 * locale, and to English only when that locale has no language, so every caller receives a usable
 * locale instead of an empty one.
 */
fun resolveLocale(appLocale: AppLocale, systemLocale: Locale): Locale = when (appLocale) {
    AppLocale.SystemDefault -> systemLocale
    is AppLocale.Explicit -> {
        val explicitLocale = Locale.forLanguageTag(appLocale.languageTag)
        if (isSupported(explicitLocale)) explicitLocale else systemOrEnglish(systemLocale)
    }
}

private fun systemOrEnglish(systemLocale: Locale): Locale =
    if (systemLocale.language.isEmpty()) Locale.ENGLISH else systemLocale

private fun isSupported(locale: Locale): Boolean = locale.language in SUPPORTED_LANGUAGES
