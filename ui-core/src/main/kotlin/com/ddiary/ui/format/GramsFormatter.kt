package com.ddiary.ui.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Meal numbers outside the meal form (UI spec 0013 section 2). */
class GramsFormatter(private val locale: Locale) {
    /** Whole grams, like the form's total. */
    fun format(grams: Double): String =
        String.format(locale, "%d", BigDecimal.valueOf(grams).setScale(0, RoundingMode.HALF_UP).toLong())

    /** The portion factor keeps its fraction: ×1.5 is not ×2. */
    fun formatFactor(factor: Double): String {
        val plain = BigDecimal.valueOf(factor)
            .setScale(FACTOR_DECIMALS, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
        return plain.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    }

    private companion object {
        const val FACTOR_DECIMALS = 2
    }
}
