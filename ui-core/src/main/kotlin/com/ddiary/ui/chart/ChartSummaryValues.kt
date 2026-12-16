package com.ddiary.ui.chart

import com.ddiary.domain.glucose.GlucosePlausibilityStatus

internal data class ChartSummaryValues(
    val latest: String,
    val lowest: String,
    val highest: String,
    val unit: String,
)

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
