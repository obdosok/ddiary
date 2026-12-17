package com.ddiary.ui.chart

import java.time.LocalDate

/** Display inputs of the chart screen: formatting, UTC-offset lookup, and today's local date. */
data class ChartDisplay(
    val formatting: ChartFormatting,
    val offsetSecondsAt: (Long) -> Int,
    val today: () -> LocalDate,
)
