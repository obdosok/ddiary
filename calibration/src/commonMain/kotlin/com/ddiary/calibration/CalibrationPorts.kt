package com.ddiary.calibration

import com.ddiary.dataf.CalibrationCheckRepository
import com.ddiary.diary.GlucoseHistoryReadRepository

/** What [CalibrationCoordinator] reads and writes besides Level A imports: `:data-f`, the fingersticks, the setting. */
class CalibrationPorts(
    val store: DirectSensorStore,
    val checks: CalibrationCheckRepository,
    val fingersticks: GlucoseHistoryReadRepository,
    val setting: CalibrationSetting,
)
