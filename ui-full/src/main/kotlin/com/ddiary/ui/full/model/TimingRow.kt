package com.ddiary.ui.full.model

/** One bolus insulin with its current and default curve timing in minutes. */
data class TimingRow(
    val insulinId: String,
    val name: String,
    val peakMinutes: Double,
    val durationMinutes: Double,
    val defaultPeakMinutes: Double,
    val defaultDurationMinutes: Double,
    val origin: ModelOrigin,
)
