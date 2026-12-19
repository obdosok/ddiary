package com.ddiary.calibration

import com.ddiary.domain.EventTime

/** One factory minute of a sensor session, as the decryptor reported it. */
data class FactoryMinute(val time: EventTime, val mgDl: Double)
