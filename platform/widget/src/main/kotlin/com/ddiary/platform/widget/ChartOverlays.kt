package com.ddiary.platform.widget

/** What the chart draws besides the readings: the Level B target band and the Level F forecast points. */
data class ChartOverlays(
    val rangeBandMgDl: Pair<Double, Double>? = null,
    val forecast: List<WidgetForecastPoint>? = null,
)
