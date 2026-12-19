package com.ddiary.calibration

import com.ddiary.dataf.SensorReadingRepository
import com.ddiary.dataf.SensorSessionRepository

/** The `:data-f` repositories the pipeline writes to. */
class DirectSensorStore(
    val sessions: SensorSessionRepository,
    val readings: SensorReadingRepository,
)
