package com.ddiary.ui.full.home

import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange

/** Immutable Level B Home state from the four `:insights` observations (UI spec 0014). */
data class LevelBHomeState(
    val range: TargetRange,
    val status: RangeStatus?,
    val trend: GlucoseTrend?,
    val timeInRange: TimeInRange?,
)
