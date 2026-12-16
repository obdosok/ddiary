package com.ddiary.ui.format

import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Presentation-only gram formatting for meal rows: no rounding, locale decimal separator. */
class GramsFormatter(private val locale: Locale) {
    fun format(grams: Double): String {
        val plain = BigDecimal.valueOf(grams).stripTrailingZeros().toPlainString()
        return plain.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    }
}
