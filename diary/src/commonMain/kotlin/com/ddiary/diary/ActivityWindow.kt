package com.ddiary.diary

import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession

/** Activity samples and sessions of one chart window; never interpreted (docs/specs/0004-diary.md section 12). */
data class ActivityWindow(
    val samples: List<ActivitySample>,
    val sessions: List<ActivitySession>,
)
