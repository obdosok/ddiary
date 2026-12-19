package com.ddiary.ui.screen.pen

/** One new dose row of the Result state; [recordId] is the saved record the air-shot switch edits. */
data class PenDoseRow(
    val recordId: String,
    val timeText: String,
    val doseText: String,
    val isAirShot: Boolean,
)
