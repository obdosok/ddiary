package com.ddiary.ui.screen.chart

import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private const val ONE_DAY = 1L
private const val TWO_DAYS = 2L

internal fun chartLocalDateAt(utcMs: Long, offsetSeconds: Int): LocalDate =
    Instant.ofEpochMilli(utcMs)
        .atOffset(ZoneOffset.ofTotalSeconds(offsetSeconds))
        .toLocalDate()

internal fun chartStartOfDayUtcMs(date: LocalDate, converter: LocalDateTimeConverter): Long =
    converter.toEventTime(date.atStartOfDay()).utcEpochMs

internal fun chartDayViewport(date: LocalDate, converter: LocalDateTimeConverter): ChartViewport =
    ChartViewport.day(
        dayStartUtcMs = chartStartOfDayUtcMs(date, converter),
        dayEndUtcMs = chartStartOfDayUtcMs(date.plusDays(ONE_DAY), converter),
    )

/** The jumped day shows it with one day on either side in the minimap (UI spec 0006). */
internal fun chartDayLoadedRange(date: LocalDate, converter: LocalDateTimeConverter): ChartLoadedRange =
    ChartLoadedRange(
        fromUtcMs = chartStartOfDayUtcMs(date.minusDays(ONE_DAY), converter),
        toUtcMs = chartStartOfDayUtcMs(date.plusDays(TWO_DAYS), converter),
    )

internal fun chartDefaultLoadedRange(nowUtcMs: Long): ChartLoadedRange =
    ChartLoadedRange(fromUtcMs = nowUtcMs - ChartSpan.THREE_DAYS.millis, toUtcMs = nowUtcMs)

internal fun chartEmptyStateForViewport(viewport: ChartViewport, state: ChartUiState): ChartEmptyState? {
    if (state.points.any { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }) return null
    return when {
        state.points.isEmpty() && state.emptyState == ChartEmptyState.NO_DATA_SOURCE ->
            ChartEmptyState.NO_DATA_SOURCE
        state.isLoading -> state.emptyState
        else -> ChartEmptyState.NO_READINGS_IN_WINDOW
    }
}
