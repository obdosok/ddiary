package com.ddiary.domain.insulin

/**
 * One completed NFC read of a smart pen: its model and serial plus the dose entries in the pen's
 * log, with their instants already on the phone's clock (docs/specs/0004-diary.md section 2).
 */
data class PenScan(
    val model: String,
    val serial: String,
    val readings: List<PenDoseReading>,
)
