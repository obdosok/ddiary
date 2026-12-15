package com.ddiary.diary

/**
 * The user's basal reminder schedule: one insulin and 1 or 2 daily doses sorted by local minute
 * (UI spec 0005). Absence of a schedule (`null`) means Off; the standard doses are stored as
 * typed and never adjusted.
 */
@ConsistentCopyVisibility
data class BasalSchedule private constructor(
    val insulinId: String,
    val doses: List<ScheduledBasalDose>,
) {
    init {
        require(insulinId.isNotBlank()) { "Basal schedule insulin id must be non-blank" }
        require(doses.size in 1..2) { "A basal schedule has 1 or 2 doses" }
        if (doses.size == 2) {
            val forward = doses[1].localMinuteOfDay - doses[0].localMinuteOfDay
            val circular = minOf(forward, MINUTES_PER_DAY - forward)
            require(circular >= MIN_DOSE_GAP_MINUTES) {
                "Two basal doses must be at least 2 hours apart"
            }
        }
    }

    companion object {
        operator fun invoke(insulinId: String, doses: List<ScheduledBasalDose>): BasalSchedule =
            BasalSchedule(insulinId, doses.sortedBy { it.localMinuteOfDay })

        private const val MINUTES_PER_DAY = 1_440
        private const val MIN_DOSE_GAP_MINUTES = 120
    }
}
