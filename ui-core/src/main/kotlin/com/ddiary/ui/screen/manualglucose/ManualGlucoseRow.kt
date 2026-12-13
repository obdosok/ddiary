package com.ddiary.ui.screen.manualglucose

/** Display row carrying only the neutral out-of-range marker (docs/specs/ui/0001-manual-glucose.md). */
data class ManualGlucoseRow(
    val id: String,
    val valueText: String,
    val eventTimeText: String,
    val isOutOfRange: Boolean,
)
