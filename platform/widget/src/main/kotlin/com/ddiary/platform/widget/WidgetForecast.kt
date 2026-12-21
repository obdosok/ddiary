package com.ddiary.platform.widget

/** One forecast step, ready to draw: the module draws it and interprets nothing (UI spec 0015 section 2). */
data class WidgetForecastPoint(val utcMs: Long, val mgDl: Double, val lowMgDl: Double, val highMgDl: Double)

/** The Level F forecast of the next hour with the footer texts shown while it is drawn. */
data class WidgetForecast(
    val points: List<WidgetForecastPoint>,
    val caption: String,
    val shortCaption: String,
)
