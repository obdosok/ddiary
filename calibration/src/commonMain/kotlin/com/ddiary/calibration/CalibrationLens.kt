package com.ddiary.calibration

import com.ddiary.domain.EventTime

/**
 * Turns a factory value into the value shown in Level A. [serial] is the sensor of the minute, so a lens
 * that belongs to one session shows the factory value for any other sensor.
 */
fun interface CalibrationLens {
    fun apply(factoryMgDl: Double, time: EventTime, serial: String): Double
}
