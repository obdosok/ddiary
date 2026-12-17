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
import kotlin.math.abs
import kotlin.math.round

private const val MG_DL_FRACTION_DIGITS = 0
private const val MMOL_L_FRACTION_DIGITS = 1
private const val MMOL_L_DELTA_ROUNDING_FACTOR = 10.0
private const val NON_BREAKING_SPACE = "\u00A0"
private const val EN_DASH = "\u2013"
private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"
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

    fun formatRange(
        minMgDl: Double,
        maxMgDl: Double,
        unit: DisplayUnit,
        includeUnit: Boolean = true,
    ): String {
        val min = formatNumber(GlucoseValue.fromMgDl(minMgDl), unit)
        val max = formatNumber(GlucoseValue.fromMgDl(maxMgDl), unit)
        val bounds = min + EN_DASH + max
        return if (includeUnit) bounds + NON_BREAKING_SPACE + formatUnit(unit) else bounds
    }

    /**
     * Signed 5-minute delta in the display unit without the unit; a value that rounds to zero
     * has no sign (docs/specs/ui/0014-level-b-basics.md section 2).
     */
    fun formatDelta(deltaMgDl: Double, unit: DisplayUnit): String {
        val rounded = when (unit) {
            DisplayUnit.MG_DL -> round(deltaMgDl)
            DisplayUnit.MMOL_L ->
                round((deltaMgDl / GlucoseValue.MG_DL_PER_MMOL_L) * MMOL_L_DELTA_ROUNDING_FACTOR) /
                    MMOL_L_DELTA_ROUNDING_FACTOR
        }
        val normalized = if (rounded == 0.0) 0.0 else rounded
        val digits = if (unit == DisplayUnit.MG_DL) MG_DL_FRACTION_DIGITS else MMOL_L_FRACTION_DIGITS
        val text = numberFormat(digits).format(abs(normalized))
        return when {
            normalized > 0.0 -> PLUS_SIGN + text
            normalized < 0.0 -> MINUS_SIGN + text
            else -> text
        }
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
                val glucose = when (unit) {
                    DisplayUnit.MG_DL -> GlucoseValue.fromMgDl(value)
                    DisplayUnit.MMOL_L -> GlucoseValue.fromMmolL(value)
                }
                GlucoseInputParseResult.Valid(glucose)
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
