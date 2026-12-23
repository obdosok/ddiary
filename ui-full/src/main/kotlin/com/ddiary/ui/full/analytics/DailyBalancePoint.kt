package com.ddiary.ui.full.analytics

import java.time.LocalDate

/** One day from 04:00 to 04:00; ISF values are in mg/dL per unit, null without a value. */
data class DailyBalancePoint(
    val date: LocalDate,
    val isfMgDlPerU: Double?,
    val medianMgDlPerU: Double?,
    val bolusUnits: Double,
    val basalUnits: Double,
)
