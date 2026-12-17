package com.ddiary.ui.screen.composer

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Formats meal form numbers; input parsing accepts comma or point without rounding (UI spec 0003). */
class MealNumberFormatter(private val locale: Locale) {
    fun formatCount(value: Double): String = format(value, COUNT_DECIMALS)

    fun formatMacro(value: Double): String = format(value, MACRO_DECIMALS)

    fun formatWhole(value: Double): String = format(value, WHOLE_DECIMALS)

    private fun format(value: Double, decimals: Int): String {
        val rounded = BigDecimal.valueOf(value)
            .setScale(decimals, RoundingMode.HALF_UP)
            .let { if (it.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else it.stripTrailingZeros() }
            .toPlainString()
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        return if (separator == '.') rounded else rounded.replace('.', separator)
    }

    private companion object {
        const val WHOLE_DECIMALS = 0
        const val COUNT_DECIMALS = 2
        const val MACRO_DECIMALS = 1
    }
}

private val MEAL_NUMBER_INPUT = Regex("""^[+-]?(?:\d+(?:[.,]\d*)?|[.,]\d+)$""")

internal fun parseMealNumber(text: String): Double? {
    val trimmed = text.trim()
    if (!MEAL_NUMBER_INPUT.matches(trimmed)) return null
    return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
