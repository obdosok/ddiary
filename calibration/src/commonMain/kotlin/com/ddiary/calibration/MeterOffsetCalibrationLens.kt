package com.ddiary.calibration

import com.ddiary.domain.EventTime

/**
 * Shows factory + [MeterOffsetLens.offsetAt], never below 1 mg/dL and never rounded (spec 0010 item 9).
 * [usedChecks] are one session's used checks only; the caller builds a lens per session and binds it to its
 * sensor (the coordinator does), so [serial] is not checked here. Total: a
 * non-finite result shows the floor.
 */
class MeterOffsetCalibrationLens(
    private val usedChecks: List<UsedCheck>,
    private val offsets: MeterOffsetLens = MeterOffsetLens(),
) : CalibrationLens {
    override fun apply(factoryMgDl: Double, time: EventTime, serial: String): Double {
        val shown = factoryMgDl + offsets.offsetAt(time, usedChecks)
        return if (shown.isFinite() && shown >= MeterOffsetMethod.FLOOR_MG_DL) shown else MeterOffsetMethod.FLOOR_MG_DL
    }
}
