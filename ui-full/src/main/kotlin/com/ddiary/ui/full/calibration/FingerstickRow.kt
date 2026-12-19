package com.ddiary.ui.full.calibration

import java.time.LocalTime

/** One fingerstick of the current sensor; [excluded] wins over [kind] for the chip. Values are in mg/dL. */
data class FingerstickRow(
    val recordId: String,
    val time: LocalTime,
    val meterMgDl: Double,
    val factoryMgDl: Double?,
    val kind: CheckKind,
    val offsetMgDl: Double?,
    val excluded: Boolean,
)
