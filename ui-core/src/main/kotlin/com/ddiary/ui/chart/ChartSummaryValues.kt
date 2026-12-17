package com.ddiary.ui.chart

import com.ddiary.domain.glucose.GlucosePlausibilityStatus

internal data class ChartSummaryValues(
    val latest: String,
    val lowest: String,
    val highest: String,
    val unit: String,
)

internal data class ChartSummaryEventCounts(
    val boluses: Int,
    val basalDoses: Int,
    val meals: Int,
    val fingersticks: Int,
)

internal fun chartSummaryEventCounts(
    points: List<ChartPoint>,
    events: List<ChartEvent>,
    viewport: ChartViewport,
): ChartSummaryEventCounts {
    val visibleEvents = events.filter { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
    val fingersticks = visibleChartPoints(points, viewport).count { it.isManual }
    return ChartSummaryEventCounts(
        boluses = visibleEvents.count { it.kind == ChartEventKind.BOLUS },
        basalDoses = visibleEvents.count { it.kind == ChartEventKind.BASAL },
        meals = visibleEvents.count { it.kind == ChartEventKind.MEAL },
        fingersticks = fingersticks,
    )
}

internal fun chartSummaryValues(
    points: List<ChartPoint>,
    viewport: ChartViewport,
    formatting: ChartFormatting,
): ChartSummaryValues {
    val numeric = points.filter {
        it.utcMs in viewport.startUtcMs..viewport.endUtcMs &&
            (it.status == GlucosePlausibilityStatus.OK || it.status == GlucosePlausibilityStatus.OUT_OF_RANGE)
    }
    val latest = numeric.maxByOrNull { it.utcMs }?.value
    val lowest = numeric.minByOrNull { it.value.mgDl }?.value
    val highest = numeric.maxByOrNull { it.value.mgDl }?.value
    val formatter = formatting.formatter
    val unit = formatting.unit
    return ChartSummaryValues(
        latest = latest?.let { formatter.formatValue(it, unit) } ?: NO_VALUE_PLACEHOLDER,
        lowest = lowest?.let { formatter.formatValue(it, unit) } ?: NO_VALUE_PLACEHOLDER,
        highest = highest?.let { formatter.formatValue(it, unit) } ?: NO_VALUE_PLACEHOLDER,
        unit = formatter.formatUnit(unit),
    )
}

private const val NO_VALUE_PLACEHOLDER = "\u2014"
