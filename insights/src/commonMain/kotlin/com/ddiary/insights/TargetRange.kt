package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL

/**
 * The user's own target range; it is never presented as a recommendation, and the default's
 * source tag and citation live in docs/specs/0007-insights.md §1.
 */
data class TargetRange(val low: GlucoseValue, val high: GlucoseValue) {
    init {
        require(isValidRange(low, high)) { invalidRangeMessage(low, high) }
    }

    /**
     * Classifies [value] against this range with inclusive bounds; `LO` is below and `HI` is above
     * regardless of the stored value (docs/specs/0007-insights.md §4).
     */
    fun statusOf(value: GlucoseValue, status: GlucosePlausibilityStatus): RangeStatus = when (status) {
        GlucosePlausibilityStatus.LO -> RangeStatus.BELOW
        GlucosePlausibilityStatus.HI -> RangeStatus.ABOVE
        else -> when {
            value.mgDl < low.mgDl -> RangeStatus.BELOW
            value.mgDl > high.mgDl -> RangeStatus.ABOVE
            else -> RangeStatus.IN_RANGE
        }
    }

    companion object {
        /** Default 70–180 mg/dL (docs/specs/0007-insights.md §1). */
        val DEFAULT: TargetRange = TargetRange(
            low = GlucoseValue.fromMgDl(70.0),
            high = GlucoseValue.fromMgDl(180.0),
        )

        /** Returns a range, or `null` under the same conditions [TargetRange.init] rejects. */
        fun orNull(low: GlucoseValue, high: GlucoseValue): TargetRange? =
            if (isValidRange(low, high)) TargetRange(low, high) else null
    }
}

private fun isValidRange(low: GlucoseValue, high: GlucoseValue): Boolean =
    low.mgDl in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL &&
        high.mgDl in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL &&
        low.mgDl < high.mgDl

private fun invalidRangeMessage(low: GlucoseValue, high: GlucoseValue): String = when {
    low.mgDl !in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL ->
        "Target range low must be within $MIN_PLAUSIBLE_MG_DL..$MAX_PLAUSIBLE_MG_DL mg/dL, got ${low.mgDl}"
    high.mgDl !in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL ->
        "Target range high must be within $MIN_PLAUSIBLE_MG_DL..$MAX_PLAUSIBLE_MG_DL mg/dL, got ${high.mgDl}"
    else -> "Target range low must be below high, got ${low.mgDl} and ${high.mgDl}"
}
