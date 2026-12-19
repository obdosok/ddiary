package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** Turns a factory value into the value shown in Level A; the meter lens arrives with T08.3. */
fun interface CalibrationLens {
    fun apply(factoryMgDl: Double, time: EventTime): Double
}
