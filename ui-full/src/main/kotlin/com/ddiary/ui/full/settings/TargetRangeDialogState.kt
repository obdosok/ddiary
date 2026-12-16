package com.ddiary.ui.full.settings

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.TargetRangeCheck

/** Open state of the target-range dialog; null dialog state means it is closed (UI spec 0014). */
data class TargetRangeDialogState(
    val lowText: String,
    val highText: String,
    val unit: DisplayUnit,
    val validation: TargetRangeCheck,
    val saving: Boolean = false,
    val saveError: Boolean = false,
)
