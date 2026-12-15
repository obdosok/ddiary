package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinUnits

/** One scheduled basal dose at a local minute of the day (UI spec 0005). */
data class ScheduledBasalDose(
    val localMinuteOfDay: Int,
    val standardDose: InsulinUnits,
) {
    init {
        require(localMinuteOfDay in 0 until MINUTES_PER_DAY) {
            "Local minute of day must be within 0..1439"
        }
        require(standardDose.units > 0.0) {
            "Standard basal dose must be greater than 0"
        }
    }

    private companion object {
        const val MINUTES_PER_DAY = 1_440
    }
}
