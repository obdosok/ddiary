package com.ddiary.diary

/**
 * Standard-visible glucose readings and visible events inside the chart's window
 * (docs/specs/0004-diary.md, UI spec 0006). Doses exclude air shots.
 */
data class ChartWindow(
    val readings: List<GlucoseReading>,
    val doses: List<InsulinRecord> = emptyList(),
    val meals: List<MealReading> = emptyList(),
)
