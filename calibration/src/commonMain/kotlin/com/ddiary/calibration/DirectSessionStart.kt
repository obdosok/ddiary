package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** A sensor session began or was seen again; [startedAt] carries the start time and its local offset. */
data class DirectSessionStart(
    val serial: String,
    val family: String,
    val startedAt: EventTime,
)
