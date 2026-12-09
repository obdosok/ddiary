package com.ddiary.domain

/**
 * Optional out-of-range flag reported by a glucose data source (e.g., CGM sensor).
 */
enum class GlucoseSourceFlag {
    LO,
    HI,
}

/**
 * Raw glucose reading in mg/dL as reported by an external source before plausibility
 * validation. Unlike [GlucoseValue], accepts any Double (including <= 0, NaN, or Infinity).
 */
data class RawGlucoseReading(
    val mgDl: Double,
    val sourceFlag: GlucoseSourceFlag? = null,
)

/**
 * Level A plausibility classification status for a raw glucose reading.
 */
enum class GlucosePlausibilityStatus {
    OK,
    IMPLAUSIBLE,
    LO,
    HI,
}

private const val MIN_PLAUSIBLE_MG_DL: Double = 30.0
private const val MAX_PLAUSIBLE_MG_DL: Double = 500.0

/**
 * Classifies a [RawGlucoseReading] without throwing:
 * - Source flags [GlucoseSourceFlag.LO] / [GlucoseSourceFlag.HI] map directly to
 *   [GlucosePlausibilityStatus.LO] / [GlucosePlausibilityStatus.HI].
 * - Otherwise finite values in 30.0..500.0 mg/dL inclusive map to [GlucosePlausibilityStatus.OK].
 * - Everything else maps to [GlucosePlausibilityStatus.IMPLAUSIBLE].
 */
fun classifyGlucosePlausibility(reading: RawGlucoseReading): GlucosePlausibilityStatus =
    when (reading.sourceFlag) {
        GlucoseSourceFlag.LO -> GlucosePlausibilityStatus.LO
        GlucoseSourceFlag.HI -> GlucosePlausibilityStatus.HI
        null ->
            if (reading.mgDl.isFinite() && reading.mgDl in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL) {
                GlucosePlausibilityStatus.OK
            } else {
                GlucosePlausibilityStatus.IMPLAUSIBLE
            }
    }
