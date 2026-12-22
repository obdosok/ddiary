package com.ddiary.ui.chart

/**
 * Immutable render input of the chart canvas and readout: the chart window points and events,
 * visible viewport, span, display formatting, UTC-offset lookup, and the empty state of the
 * chart area, the loaded range's activity for the band, and its sleep for the strip (only the fullscreen chart
 * fills it) (UI spec 0006, 0018; docs/specs/0006-ui-core.md).
 */
data class ChartCanvasState(
    val points: List<ChartPoint>,
    val viewport: ChartViewport,
    val span: ChartSpan,
    val formatting: ChartFormatting,
    val offsetSecondsAt: (Long) -> Int,
    val emptyState: ChartEmptyState? = null,
    val events: List<ChartEvent> = emptyList(),
    val activity: ChartActivityData = ChartActivityData(),
    val sleep: ChartSleepData = ChartSleepData(),
    val awayFromLiveEnd: Boolean = false,
)
