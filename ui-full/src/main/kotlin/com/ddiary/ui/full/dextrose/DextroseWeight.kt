package com.ddiary.ui.full.dextrose

import java.util.Locale
import kotlin.math.round

internal const val MIN_TABLET_GRAMS = 0.5
internal const val MAX_TABLET_GRAMS = 20.0
private const val TENTHS = 10.0

/** The typed tablet weight, 0.5 to 20 g with one decimal; a comma counts as the decimal mark. Null when invalid. */
internal fun parseTabletGrams(text: String): Double? {
    val trimmed = text.trim().replace(',', '.')
    return trimmed.takeIf { TABLET_PATTERN.matches(it) }
        ?.toDoubleOrNull()
        ?.takeIf { it in MIN_TABLET_GRAMS..MAX_TABLET_GRAMS }
}

/** "4" for a whole number of grams, else one decimal in the locale's mark ("4.5", "4,5"). */
internal fun formatGrams(grams: Double, locale: Locale): String {
    val tenths = round(grams * TENTHS) / TENTHS
    return if (tenths % 1.0 == 0.0) {
        String.format(locale, "%d", tenths.toLong())
    } else {
        String.format(locale, "%.1f", tenths)
    }
}

private val TABLET_PATTERN = Regex("""\d{1,2}(\.\d)?""")
