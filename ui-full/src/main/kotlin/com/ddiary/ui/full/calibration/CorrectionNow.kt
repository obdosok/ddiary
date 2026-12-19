package com.ddiary.ui.full.calibration

import java.time.LocalTime

/** What the correction is at the current minute, from which fingerstick, and the newest factory value. */
data class CorrectionNow(val offsetMgDl: Double, val fromTime: LocalTime, val factoryNowMgDl: Double?)
