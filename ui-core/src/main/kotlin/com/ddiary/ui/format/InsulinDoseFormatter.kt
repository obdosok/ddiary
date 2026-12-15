package com.ddiary.ui.format

import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinUnits
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val NUMERIC_INPUT = Regex("""^[+-]?\d+(?:[.,]\d+)?$""")

/**
 * Presentation-only insulin dose parsing and formatting (docs/specs/ui/0002-manual-insulin-logging.md).
 * A dose is never rounded on input or when shown in the duplicate prompt.
 */
class InsulinDoseFormatter(private val locale: Locale) {
    fun parse(text: String): InsulinDoseParseResult {
        val trimmed = text.trim()
        val value = if (NUMERIC_INPUT.matches(trimmed)) trimmed.replace(',', '.').toDoubleOrNull() else null
        return when {
            trimmed.isEmpty() -> InsulinDoseParseResult.Empty
            value == null || !value.isFinite() -> InsulinDoseParseResult.NotANumber
            value <= 0.0 -> InsulinDoseParseResult.NotPositive
            else -> InsulinDoseParseResult.Valid(InsulinUnits(value))
        }
    }

    fun formatDose(units: InsulinUnits): String {
        val plain = BigDecimal.valueOf(units.units).stripTrailingZeros().toPlainString()
        return plain.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    }

    fun formatTime(eventTime: EventTime): String {
        val offset = ZoneOffset.ofTotalSeconds(eventTime.utcOffsetSeconds)
        val local = Instant.ofEpochMilli(eventTime.utcEpochMs).atOffset(offset)
        return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(local)
    }

    fun formatTimeOfDay(localTime: LocalTime): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(localTime)
}
