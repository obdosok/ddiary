package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** Shows the factory value unchanged, with no rounding. */
object IdentityCalibrationLens : CalibrationLens {
    override fun apply(factoryMgDl: Double, time: EventTime): Double = factoryMgDl
}
