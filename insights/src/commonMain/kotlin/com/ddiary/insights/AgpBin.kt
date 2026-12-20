package com.ddiary.insights

/** Percentiles in mg/dL of one 15-minute local time-of-day bin. */
data class AgpBin(
    val outerLow: Double,
    val quartileLow: Double,
    val median: Double,
    val quartileHigh: Double,
    val outerHigh: Double,
)
