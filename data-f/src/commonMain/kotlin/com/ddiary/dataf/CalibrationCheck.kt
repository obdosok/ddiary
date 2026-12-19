package com.ddiary.dataf

/**
 * One Level A fingerstick inside a sensor session, paired with its factory value and rate
 * (docs/specs/0010-calibration.md item 11). Values are stored unrounded; [offsetMgDl] is after the clamp.
 */
data class CalibrationCheck(
    val glucoseRecordId: String,
    val sessionId: String,
    val checkedAtMs: Long,
    val meterMgDl: Double,
    val factoryMgDl: Double?,
    val rateMgDlPerMin: Double?,
    val verdict: CheckVerdict,
    val excluded: Boolean,
    val offsetMgDl: Double?,
    val methodVersion: Int,
)
