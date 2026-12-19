package com.ddiary.calibration

import com.ddiary.dataf.ReadingOrigin
import com.ddiary.domain.EventTime

/** One factory minute from a sensor; [factoryMgDl] is exactly what the decryptor reported. */
data class DirectMinute(
    val serial: String,
    val sensorMinute: Int,
    val time: EventTime,
    val factoryMgDl: Double,
    val origin: ReadingOrigin,
)
