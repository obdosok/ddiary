package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset

internal const val CHART_DOUBLE_TAP_SLOP_DP = 48
internal const val CHART_DOUBLE_TAP_ZOOM = 2f

/** A finished tap that hit nothing: when it ended and where, waiting for a second one (UI spec 0006). */
internal data class ChartTapRecord(val uptimeMs: Long, val position: Offset)

/** A second tap that follows [previous] within [timeoutMs] and [slopPx] is a double tap; it never delays a single tap. */
internal fun isChartDoubleTap(
    previous: ChartTapRecord?,
    downUptimeMs: Long,
    position: Offset,
    timeoutMs: Long,
    slopPx: Float,
): Boolean = previous != null &&
    downUptimeMs - previous.uptimeMs <= timeoutMs &&
    (position - previous.position).getDistance() <= slopPx
