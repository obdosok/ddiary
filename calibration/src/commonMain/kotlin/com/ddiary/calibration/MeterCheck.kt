package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** A fingerstick: the meter value exactly as entered and the time of the check. */
data class MeterCheck(val meterMgDl: Double, val time: EventTime)
