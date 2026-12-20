package com.ddiary.platform.widget

import androidx.compose.ui.unit.DpSize

/** How the widget lays out at its real size (UI spec 0015 section 2, "Widget sizes"). */
internal data class WidgetLayout(
    val compact: Boolean,
    val twoLineValue: Boolean,
    val valueSizeSp: Int,
    val chartHeightDp: Int,
)

internal const val VALUE_SIZE_SP = 34
internal const val VALUE_SIZE_NARROW_SP = 28
internal const val PADDING_DP = 8
private const val TWO_LINE_BELOW_WIDTH_DP = 180
private const val VALUE_ROW_DP = 42
private const val VALUE_ROW_NARROW_DP = 50
private const val HOUR_LABELS_DP = 14
private const val FOOTER_LINE_DP = 15
private const val MIN_CHART_DP = 12

/**
 * The chart takes the height the padding, value row(s), hour labels and footer leave, plus [extraLines]
 * more footer lines; below [MIN_CHART_DP] for the base elements there is no room and only the value row stays.
 */
internal fun widgetLayout(size: DpSize, extraLines: Int = 0): WidgetLayout {
    val twoLine = size.width.value < TWO_LINE_BELOW_WIDTH_DP
    val valueRow = if (twoLine) VALUE_ROW_NARROW_DP else VALUE_ROW_DP
    val base = 2 * PADDING_DP + valueRow + HOUR_LABELS_DP + FOOTER_LINE_DP
    val left = size.height.value.toInt() - base
    return WidgetLayout(
        compact = left < MIN_CHART_DP,
        twoLineValue = twoLine,
        valueSizeSp = if (twoLine) VALUE_SIZE_NARROW_SP else VALUE_SIZE_SP,
        chartHeightDp = (left - extraLines * FOOTER_LINE_DP).coerceAtLeast(MIN_CHART_DP),
    )
}
