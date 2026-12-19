package com.ddiary.dataf

import com.ddiary.domain.EventTime

/**
 * One physical sensor, identified by [serial]; [startedAt] comes from the sensor's age. [state] and
 * [family] are opaque codes owned by `:cgm-direct` (docs/specs/0009-data-f.md).
 */
data class SensorSession(
    val id: String,
    val serial: String,
    val family: String,
    val startedAt: EventTime,
    val endedAtMs: Long?,
    val state: String,
    val updatedAtMs: Long,
)
