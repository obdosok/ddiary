package com.ddiary.ui.screen.history

import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

/** Localized copy of the activity row and the imported session details (UI spec 0018 section 6). */
data class HistoryActivityDisplay(
    val types: Map<ActivityType, String>,
    val intensities: Map<ActivityIntensity, String>,
    val durationTemplate: String,
    /** Trailing time range of the row, e.g. "08:00–08:30". */
    val rowRangeTemplate: String,
    val detailRangeTemplate: String,
    val detailIntensityTemplate: String,
    val detailSourceTemplate: String,
    val sourceManual: String,
    val sourceHealthConnect: String,
)
