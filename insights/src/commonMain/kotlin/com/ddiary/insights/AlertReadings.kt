package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

/** The recent [window] of readings and the newest reading [latest], which may be older than the window. */
data class AlertReadings(val window: List<GlucoseReading>, val latest: GlucoseReading?)
