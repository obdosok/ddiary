package com.ddiary.ui.screen.chart

import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport

/**
 * The state with the forecast's future [headroomMs] (UI spec 0006): the default loaded range ends that long after
 * now, a following window moves to the new live end, and any other window is kept inside the new range.
 */
internal fun ChartUiState.withForecastHeadroom(headroomMs: Long, nowUtcMs: Long): ChartUiState {
    val headroom = headroomMs.coerceAtLeast(0L)
    val liveEnd = nowUtcMs + headroom
    val loadedRange = if (navigation.customRange || navigation.loadedRange == null) {
        navigation.loadedRange
    } else {
        ChartLoadedRange(nowUtcMs - ChartSpan.THREE_DAYS.millis, liveEnd)
    }
    val withHeadroom = copy(forecastHeadroomMs = headroom, navigation = navigation.copy(loadedRange = loadedRange))
    val current = viewport ?: return withHeadroom
    val moved = if (followingNow) {
        val keepsDefault = current.spanMillis == chartDefaultSpanMs(forecastHeadroomMs)
        ChartViewport.endingAt(liveEnd, if (keepsDefault) chartDefaultSpanMs(headroom) else current.spanMillis)
    } else {
        current.panBy(deltaMs = 0L, loadedRange = loadedRange ?: chartDefaultLoadedRange(nowUtcMs, headroom))
    }
    return withHeadroom.copy(
        span = ChartSpan.matching(moved.spanMillis),
        viewport = moved,
        followingNow = moved.endUtcMs == liveEnd,
        emptyState = chartEmptyStateForViewport(moved, this),
    )
}
