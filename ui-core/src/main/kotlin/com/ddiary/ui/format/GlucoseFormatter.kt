package com.ddiary.ui.format

import com.ddiary.domain.EventTime
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.round

private const val MG_DL_FRACTION_DIGITS = 0
private const val MMOL_L_FRACTION_DIGITS = 1
private const val NON_BREAKING_SPACE = "\u00A0"
private const val EN_DASH = "\u2013"
private val NUMERIC_INPUT = Regex("""^[+-]?\d+(?:[.,]\d+)?$""")

/**
 * Presentation-only `DisplayUnit` formatting and UI-owned text parsing
 * (docs/specs/0006-ui-core.md).
 *
 * It never classifies plausibility or stores values: `mg/dL` is rounded half-to-even for display
 * while the stored value stays exact, and `mmol/L` is rendered from `GlucoseValue.mmolL` without a
 * second rounding rule.
 */
class GlucoseFormatter(
    private val locale: Locale,
    private val unitLabels: UnitLabels,
) {
    fun format(value: GlucoseValue, unit: DisplayUnit): String =
        formatValue(value, unit) + NON_BREAKING_SPACE + formatUnit(unit)

    fun formatValue(value: GlucoseValue, unit: DisplayUnit): String = formatNumber(value, unit)

    fun formatUnit(unit: DisplayUnit): String = unitLabels.labelFor(unit)

    fun formatRange(minMgDl: Double, maxMgDl: Double, unit: DisplayUnit): String {
        val min = formatNumber(GlucoseValue.fromMgDl(minMgDl), unit)
        val max = formatNumber(GlucoseValue.fromMgDl(maxMgDl), unit)
        return min + EN_DASH + max + NON_BREAKING_SPACE + unitLabels.labelFor(unit)
    }

    fun parse(text: String, unit: DisplayUnit): GlucoseInputParseResult {
        val trimmed = text.trim()
        val value = parseNumeric(trimmed)
        // A finite input can overflow the canonical value; the domain `require` rejects it (spec 0006:142).
        return when {
            trimmed.isEmpty() -> GlucoseInputParseResult.Empty
            value == null -> GlucoseInputParseResult.NotANumber
            value <= 0.0 -> GlucoseInputParseResult.NotPositive
            else -> try {
                GlucoseInputParseResult.Valid(toGlucoseValue(value, unit))
            } catch (ignored: IllegalArgumentException) {
                GlucoseInputParseResult.NotANumber
            }
        }
    }

    /**
     * Parses the number the user typed in the display unit with the same rules as [parse];
     * `null` for blank, unparseable, non-positive, or non-finite input (UI spec 0014 section 2).
     */
    fun parseDisplayValue(text: String): Double? = parseNumeric(text.trim())?.takeIf { it > 0.0 }

    fun formatEventTime(eventTime: EventTime): String {
        val offset = ZoneOffset.ofTotalSeconds(eventTime.utcOffsetSeconds)
        val localDateTime = Instant.ofEpochMilli(eventTime.utcEpochMs).atOffset(offset)
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).format(localDateTime)
    }

    private fun formatNumber(value: GlucoseValue, unit: DisplayUnit): String = when (unit) {
        DisplayUnit.MG_DL -> numberFormat(MG_DL_FRACTION_DIGITS).format(round(value.mgDl))
        DisplayUnit.MMOL_L -> numberFormat(MMOL_L_FRACTION_DIGITS).format(value.mmolL)
    }

    private fun toGlucoseValue(value: Double, unit: DisplayUnit): GlucoseValue = when (unit) {
        DisplayUnit.MG_DL -> GlucoseValue.fromMgDl(value)
        DisplayUnit.MMOL_L -> GlucoseValue.fromMmolL(value)
    }

    private fun numberFormat(fractionDigits: Int): NumberFormat = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
        isGroupingUsed = false
    }
}

private fun parseNumeric(trimmed: String): Double? =
    if (NUMERIC_INPUT.matches(trimmed)) {
        trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    } else {
        null
    }
