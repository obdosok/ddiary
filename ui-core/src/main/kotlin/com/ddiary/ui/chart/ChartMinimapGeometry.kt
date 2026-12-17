package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color
import com.ddiary.ui.extension.ChartLineStyle
import com.ddiary.ui.format.HistoryDateFormatter
import java.util.Locale
import kotlin.math.roundToLong

private const val MILLIS_PER_DAY = 86_400_000L
private const val HALF = 2f

internal data class ChartMinimapMark(
    val kind: ChartEventKind,
    val xFraction: Float,
)

internal fun chartMinimapMarks(
    events: List<ChartEvent>,
    loadedFromUtcMs: Long,
    loadedToUtcMs: Long,
): List<ChartMinimapMark> = events
    .filter { it.utcMs in loadedFromUtcMs..loadedToUtcMs }
    .map { event ->
        ChartMinimapMark(
            kind = event.kind,
            xFraction = chartMinimapFraction(event.utcMs, loadedFromUtcMs, loadedToUtcMs),
        )
    }

internal fun chartMinimapMidnights(
    loadedFromUtcMs: Long,
    loadedToUtcMs: Long,
    offsetSecondsAt: (Long) -> Int,
): List<Long> = localWallTicks(
    fromUtcMs = loadedFromUtcMs,
    toUtcMs = loadedToUtcMs,
    stepMs = MILLIS_PER_DAY,
    offsetSecondsAt = offsetSecondsAt,
)

internal fun chartMinimapDateLabel(
    utcMs: Long,
    offsetSecondsAt: (Long) -> Int,
    locale: Locale,
): String {
    val localDate = chartLocalDateAt(utcMs, offsetSecondsAt)
    return HistoryDateFormatter(locale).formatDay(localDate.toEpochDay())
}

internal fun chartMinimapDragDeltaMs(
    deltaPx: Float,
    widthPx: Float,
    loadedFromUtcMs: Long,
    loadedToUtcMs: Long,
): Long {
    if (widthPx <= 0f) return 0L
    val spanMs = loadedToUtcMs - loadedFromUtcMs
    return (deltaPx.toDouble() / widthPx * spanMs).roundToLong()
}

internal fun chartMinimapSegmentStyle(
    point: ChartPoint,
    lineStyle: ((ChartPoint) -> ChartLineStyle)?,
    defaultColor: Color,
): ChartLineStyle = lineStyle?.invoke(point) ?: ChartLineStyle(color = defaultColor)

internal fun chartMinimapFrameHit(
    pointerX: Float,
    widthPx: Float,
    viewport: ChartViewport,
    loadedRange: ChartLoadedRange,
    minGrabWidthPx: Float,
): Boolean {
    if (widthPx <= 0f) return false
    val startX = chartMinimapFraction(viewport.startUtcMs, loadedRange.fromUtcMs, loadedRange.toUtcMs) * widthPx
    val endX = chartMinimapFraction(viewport.endUtcMs, loadedRange.fromUtcMs, loadedRange.toUtcMs) * widthPx
    val frameWidth = (endX - startX).coerceAtLeast(0f)
    val grabWidth = maxOf(frameWidth, minGrabWidthPx)
    val center = (startX + endX) / HALF
    val halfGrab = grabWidth / HALF
    return pointerX in (center - halfGrab)..(center + halfGrab)
}
