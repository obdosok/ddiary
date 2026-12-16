package com.ddiary.insights

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL

private const val MIN_DISPLAY_MMOL_L = 1.7
private const val MAX_DISPLAY_MMOL_L = 27.8

/**
 * Validates the target-range dialog fields in the display unit; `null` means an empty or
 * unparseable field. mmol/L values convert to mg/dL and clamp into the plausible range without
 * rounding (docs/specs/ui/0014-level-b-basics.md §2).
 */
fun validateTargetRange(low: Double?, high: Double?, unit: DisplayUnit): TargetRangeCheck {
    val lowError = boundError(low, unit)
    val highError = boundError(high, unit)
    return when {
        lowError != null || highError != null ->
            TargetRangeCheck.Invalid(low = lowError, high = highError, orderError = false)
        low == null || high == null ->
            TargetRangeCheck.Invalid(low = lowError, high = highError, orderError = false)
        else -> {
            val lowValue = toGlucoseValue(low, unit)
            val highValue = toGlucoseValue(high, unit)
            if (lowValue.mgDl >= highValue.mgDl) {
                TargetRangeCheck.Invalid(low = null, high = null, orderError = true)
            } else {
                TargetRangeCheck.Valid(TargetRange(low = lowValue, high = highValue))
            }
        }
    }
}

/** Inclusive bounds of the target-range fields in [unit] (UI spec 0014 section 2). */
fun targetRangeDisplayBounds(unit: DisplayUnit): ClosedFloatingPointRange<Double> = when (unit) {
    DisplayUnit.MG_DL -> MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL
    DisplayUnit.MMOL_L -> MIN_DISPLAY_MMOL_L..MAX_DISPLAY_MMOL_L
}

private fun boundError(value: Double?, unit: DisplayUnit): BoundError? = when {
    value == null -> BoundError.MISSING
    !isInDisplayBounds(value, unit) -> BoundError.OUT_OF_BOUNDS
    else -> null
}

private fun isInDisplayBounds(value: Double, unit: DisplayUnit): Boolean =
    value.isFinite() && value in targetRangeDisplayBounds(unit)

private fun toGlucoseValue(value: Double, unit: DisplayUnit): GlucoseValue = when (unit) {
    DisplayUnit.MG_DL -> GlucoseValue.fromMgDl(value)
    DisplayUnit.MMOL_L -> GlucoseValue.fromMmolL(value)
        .let { GlucoseValue.fromMgDl(it.mgDl.coerceIn(MIN_PLAUSIBLE_MG_DL, MAX_PLAUSIBLE_MG_DL)) }
}
