package com.ddiary.diary

/** Standard-visible glucose readings inside the chart's visible window (docs/specs/0004-diary.md). */
data class ChartWindow(val readings: List<GlucoseReading>)
