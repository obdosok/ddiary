package com.ddiary.domain.glucose

import com.ddiary.domain.SourceId

public const val MIN_PLAUSIBLE_MG_DL: Double = 30.0
public const val MAX_PLAUSIBLE_MG_DL: Double = 500.0

/** Classifies raw readings without throwing so implausible values stay auditable (docs/specs/0001-core-domain.md). */
fun classifyGlucosePlausibility(reading: RawGlucoseReading): GlucosePlausibilityStatus =
    when (reading.sourceFlag) {
        GlucoseSourceFlag.LO -> GlucosePlausibilityStatus.LO
        GlucoseSourceFlag.HI -> GlucosePlausibilityStatus.HI
        null -> classifyUnflagged(reading.mgDl, reading.source)
    }

private fun classifyUnflagged(mgDl: Double, source: SourceId): GlucosePlausibilityStatus =
    when {
        mgDl in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL -> GlucosePlausibilityStatus.OK
        source == SourceId.MANUAL && mgDl.isFinite() && mgDl > 0.0 -> GlucosePlausibilityStatus.OUT_OF_RANGE
        else -> GlucosePlausibilityStatus.IMPLAUSIBLE
    }
