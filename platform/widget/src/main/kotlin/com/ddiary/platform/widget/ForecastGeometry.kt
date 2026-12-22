package com.ddiary.platform.widget

/** The forecast in pixels: the line, the closed band polygon (upper edge forward, lower edge back) and "now". */
data class ForecastGeometry(val line: List<ChartPx>, val band: List<ChartPx>, val nowX: Float)
