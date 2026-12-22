package com.ddiary.ui.full.widget

import com.ddiary.ui.full.forecast.ForecastUiPoint

private const val WIDGET_HORIZON_MS = 60 * 60_000L
private const val MIN_POINTS = 2

/** The forecast points the widget draws: those in (now, now + 60 min], none when fewer than two remain. */
fun widgetForecastPoints(points: List<ForecastUiPoint>, nowMs: Long): List<ForecastUiPoint> =
    points
        .filter { it.timeMs > nowMs && it.timeMs <= nowMs + WIDGET_HORIZON_MS }
        .takeIf { it.size >= MIN_POINTS }
        .orEmpty()
