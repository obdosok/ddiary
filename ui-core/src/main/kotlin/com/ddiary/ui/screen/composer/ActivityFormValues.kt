package com.ddiary.ui.screen.composer

import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

/** Editable values of the Activity form (docs/specs/ui/0018-activity-band-and-manual-activity.md section 2). */
data class ActivityFormValues(
    val type: ActivityType = ActivityType.WALKING,
    val durationText: String = ACTIVITY_DEFAULT_MINUTES.toString(),
    val intensity: ActivityIntensity? = null,
    val note: String = "",
)
