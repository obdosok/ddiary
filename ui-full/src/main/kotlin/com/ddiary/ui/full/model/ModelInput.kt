package com.ddiary.ui.full.model

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** A typed value after validation: [Valid] holds the canonical value (null means cleared). */
internal sealed interface Entry<out T> {
    data class Valid<T>(val value: T) : Entry<T>

    data class Invalid(val error: ModelFieldError) : Entry<Nothing>
}

/** Whole minutes of a timing, or the error of each field. */
internal sealed interface TimingEntry {
    data class Valid(val peakMinutes: Int, val durationMinutes: Int) : TimingEntry

    data class Invalid(val peakError: ModelFieldError?, val durationError: ModelFieldError?) : TimingEntry
}

internal enum class ConvertedKind { ISF, CARB_FACTOR }

private const val MIN_WEIGHT_KG = 20.0
private const val MAX_WEIGHT_KG = 300.0
private const val WEIGHT_SCALE = 10.0
private val WHOLE_NUMBER = Regex("""^\d{1,6}$""")

/**
 * Parsing, validation and number formatting of UI spec 0019 section 2. ISF and the carb factor are stored in
 * mg/dL and typed in the display unit; `1 mmol/L = 18.0182 mg/dL` comes from [GlucoseValue].
 */
internal class ModelInput(private val formatter: GlucoseFormatter, private val locale: Locale) {
    /** Blank clears; otherwise 20–300 kg, kept to one decimal. */
    fun weight(text: String): Entry<Double?> {
        if (text.isBlank()) return Entry.Valid(null)
        val kg = formatter.parseDisplayValue(text)?.let { Math.round(it * WEIGHT_SCALE) / WEIGHT_SCALE }
        return if (kg != null && kg in MIN_WEIGHT_KG..MAX_WEIGHT_KG) {
            Entry.Valid(kg)
        } else {
            Entry.Invalid(ModelFieldError.WEIGHT_RANGE)
        }
    }

    /** Blank clears; otherwise a positive number in [unit], returned in mg/dL. */
    fun converted(text: String, unit: DisplayUnit): Entry<Double?> {
        if (text.isBlank()) return Entry.Valid(null)
        val typed = formatter.parseDisplayValue(text)
        val mgDl = when (unit) {
            DisplayUnit.MG_DL -> typed
            DisplayUnit.MMOL_L -> typed?.times(GlucoseValue.MG_DL_PER_MMOL_L)
        }
        return if (mgDl != null && mgDl.isFinite() && mgDl > 0.0) {
            Entry.Valid(mgDl)
        } else {
            Entry.Invalid(ModelFieldError.NOT_POSITIVE)
        }
    }

    /** Blank clears; otherwise a whole number within the bounds of [kind]. */
    fun emptying(kind: EmptyingKind, text: String): Entry<Double?> {
        if (text.isBlank()) return Entry.Valid(null)
        val whole = text.trim().takeIf { WHOLE_NUMBER.matches(it) }?.toIntOrNull()
        return if (whole != null && whole in kind.min..kind.max) {
            Entry.Valid(whole.toDouble())
        } else {
            Entry.Invalid(kind.error)
        }
    }

    /** Whole minutes with `0 < peak < duration / 2`. */
    fun timing(peakText: String, durationText: String): TimingEntry {
        val peak = wholeMinutes(peakText)
        val duration = wholeMinutes(durationText)
        if (peak == null || duration == null) {
            return TimingEntry.Invalid(
                peakError = ModelFieldError.NOT_POSITIVE.takeIf { peak == null },
                durationError = ModelFieldError.NOT_POSITIVE.takeIf { duration == null },
            )
        }
        return if (peak * 2 < duration) {
            TimingEntry.Valid(peak, duration)
        } else {
            TimingEntry.Invalid(null, ModelFieldError.TIMING_ORDER)
        }
    }

    fun weightText(kg: Double): String = decimal(kg, 1)

    /** [mgDl] in [unit]: mg/dL whole, mmol/L one decimal for ISF and two for the carb factor. */
    fun convertedText(mgDl: Double, unit: DisplayUnit, kind: ConvertedKind): String = when (unit) {
        DisplayUnit.MG_DL -> decimal(mgDl, 0)
        DisplayUnit.MMOL_L -> decimal(
            mgDl / GlucoseValue.MG_DL_PER_MMOL_L,
            if (kind == ConvertedKind.ISF) 1 else 2,
        )
    }

    /** A whole number of minutes above 0, or null. */
    private fun wholeMinutes(text: String): Int? =
        text.trim().takeIf { WHOLE_NUMBER.matches(it) }?.toIntOrNull()?.takeIf { it > 0 }

    private fun decimal(value: Double, digits: Int): String =
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
            isGroupingUsed = false
        }.format(value)

    /** Peak and duration of a row as whole minutes. */
    fun minutes(value: Double): Int = value.roundToInt()
}
