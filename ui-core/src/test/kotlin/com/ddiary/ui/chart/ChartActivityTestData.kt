package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

internal fun session(id: String, startUtcMs: Long, endUtcMs: Long) =
    ChartActivitySession(
        id = id,
        startUtcMs = startUtcMs,
        endUtcMs = endUtcMs,
        type = ActivityType.RUNNING,
        intensity = null,
        source = SourceId.HEALTH_CONNECT,
    )

internal fun testActivityLabels() = ChartActivityLabels(
    types = ActivityType.entries.associateWith { it.code.replaceFirstChar(Char::uppercase) } +
        (ActivityType.RUNNING to "Running") +
        (ActivityType.CYCLING to "Cycling"),
    intensities = ActivityIntensity.entries.associateWith { it.code.replaceFirstChar(Char::uppercase) },
    sourceManual = "Manual",
    sourceHealthConnect = "Health Connect",
    menuLine = "%1\$s · %2\$s",
    range = "%1\$s to %2\$s",
    duration = "%1\$d min",
    intensityLine = "Intensity: %1\$s",
    sourceLine = "Source: %1\$s",
    sessionDescription = "%1\$s, %2\$s to %3\$s",
    scaleBpm = "180 bpm",
    scaleSteps = "160 steps/min",
    heartRateDescription = "Heart rate, %1\$d to %2\$d bpm",
    stepsDescription = "Steps, %1\$d to %2\$d per minute",
    stepsStripDescription = "Steps, up to %1\$d per minute",
    pointHeartRate = "%1\$s · %2\$d bpm",
    pointSteps = "%1\$s · %2\$d steps/min",
    pointBoth = "%1\$s · %2\$d bpm · %3\$d steps/min",
    emptyDescription = "No heart rate or steps in this window",
)
