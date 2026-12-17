package com.ddiary.ui.full.home

import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.extension.ChartLineStyle

private const val OUT_OF_RANGE_WIDTH_SCALE = 1.3f
private const val IN_RANGE_WIDTH_SCALE = 1f

/**
 * Per-point range line style for the chart line-style slot: below/above use their range colour and
 * are 30% thicker; in range is neutral ink (UI spec 0014 section 2).
 */
fun rangeLineStyle(range: TargetRange, colors: RangeColors): (ChartPoint) -> ChartLineStyle = { point ->
    when (range.statusOf(point.value, point.status)) {
        RangeStatus.BELOW -> ChartLineStyle(color = colors.low, widthScale = OUT_OF_RANGE_WIDTH_SCALE)
        RangeStatus.ABOVE -> ChartLineStyle(color = colors.high, widthScale = OUT_OF_RANGE_WIDTH_SCALE)
        RangeStatus.IN_RANGE -> ChartLineStyle(color = colors.inTarget, widthScale = IN_RANGE_WIDTH_SCALE)
    }
}
