package com.ddiary.platform.widget

/** The Level F forecast of the next hour with the footer texts shown while it is drawn. */
data class WidgetForecast(
    val points: List<WidgetForecastPoint>,
    val caption: String,
    val shortCaption: String,
)
