package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

/**
 * Manual session fields for [ActivityEntryService.save] and [ActivityEntryService.edit]
 * (docs/spec.md#35-physical-activity-level-a).
 */
data class ActivityInput(
    val type: ActivityType,
    val start: EventTime,
    val durationMinutes: Int,
    val intensity: ActivityIntensity? = null,
    val note: String? = null,
)
