package com.ddiary.dataf

/** A manually entered insulin action timing for one insulin catalog id, in minutes. */
data class ManualInsulinTiming(
    val insulinId: String,
    val peakMinutes: Double,
    val durationMinutes: Double,
    val updatedAtMs: Long,
)
