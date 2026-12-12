package com.ddiary.domain.glucose

private const val MIN_PLAUSIBLE_MG_DL: Double = 30.0
private const val MAX_PLAUSIBLE_MG_DL: Double = 500.0

/** Classifies raw readings without throwing so implausible values stay auditable (docs/specs/0001-core-domain.md). */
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
