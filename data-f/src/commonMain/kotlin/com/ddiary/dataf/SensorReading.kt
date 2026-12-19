package com.ddiary.dataf

import com.ddiary.domain.EventTime

/** One sensor minute; [factoryMgDl] is stored exactly as OOP2 reported it, never rounded. */
data class SensorReading(
    val sensorMinute: Int,
    val time: EventTime,
    val factoryMgDl: Double,
    val origin: ReadingOrigin,
)
