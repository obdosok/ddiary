package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** A check with verdict `Used`: its time and its clamped, unrounded offset in mg/dL. */
data class UsedCheck(val time: EventTime, val offsetMgDl: Double)
