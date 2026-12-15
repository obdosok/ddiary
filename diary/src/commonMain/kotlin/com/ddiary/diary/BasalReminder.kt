package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinUnits

/**
 * Pinned reminder for the current scheduled basal dose (UI spec 0005). [scheduledAt] carries the
 * resolved UTC instant and offset; [standardDose] is the user's stored dose unchanged.
 */
data class BasalReminder(
    val scheduledAt: EventTime,
    val localMinuteOfDay: Int,
    val insulinId: String,
    val standardDose: InsulinUnits,
)
