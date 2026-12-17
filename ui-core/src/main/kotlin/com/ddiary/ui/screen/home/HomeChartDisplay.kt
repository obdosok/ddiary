package com.ddiary.ui.screen.home

import android.content.res.Resources
import com.ddiary.common.Clock
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.screen.chart.chartLocalDateAt
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale

/** Builds the chart display for the Home card and the fullscreen route without app-side formatting. */
fun createChartDisplay(
    resources: Resources,
    locale: Locale,
    displayUnit: DisplayUnit,
    clock: Clock,
    offsetSecondsAt: (Long) -> Int,
): ChartDisplay = ChartDisplay(
    formatting = ChartFormatting(
        unit = displayUnit,
        formatter = glucoseDisplay(resources, locale, displayUnit).formatter,
        locale = locale,
    ),
    offsetSecondsAt = offsetSecondsAt,
    today = { chartLocalDateAt(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds()) },
)
