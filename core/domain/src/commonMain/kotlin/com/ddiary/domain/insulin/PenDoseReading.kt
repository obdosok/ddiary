package com.ddiary.domain.insulin

import com.ddiary.domain.EventTime

/**
 * One dose entry of an NFC smart-pen read: the pen's own relative counter, the dispensed units,
 * and the instant mapped onto the phone's clock (docs/specs/0004-diary.md section 2).
 */
data class PenDoseReading(
    val relativeSeconds: Long,
    val units: InsulinUnits,
    val eventTime: EventTime,
)
