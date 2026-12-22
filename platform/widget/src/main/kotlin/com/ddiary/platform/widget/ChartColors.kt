package com.ddiary.platform.widget

/** ARGB colours of the bitmap, picked by the caller for the light or dark theme. */
data class ChartColors(
    val line: Int,
    val band: Int,
    val marker: Int,
    val forecastLine: Int,
    val forecastBand: Int,
    val nowLine: Int,
)
