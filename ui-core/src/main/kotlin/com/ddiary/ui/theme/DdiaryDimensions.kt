package com.ddiary.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val MIN_TOUCH_TARGET_DP = 48
private const val SCREEN_PADDING_DP = 16
private const val SECTION_SPACING_DP = 24
private const val FIELD_SPACING_DP = 16
private const val LIST_ROW_MIN_HEIGHT_DP = 56
private const val MARKER_CORNER_DP = 8
private const val MARKER_HORIZONTAL_PADDING_DP = 8
private const val MARKER_VERTICAL_PADDING_DP = 4

/** Spacing and touch-target tokens (docs/specs/0006-ui-core.md). */
object DdiaryDimensions {
    val minTouchTarget: Dp = MIN_TOUCH_TARGET_DP.dp
    val screenPadding: Dp = SCREEN_PADDING_DP.dp
    val sectionSpacing: Dp = SECTION_SPACING_DP.dp
    val fieldSpacing: Dp = FIELD_SPACING_DP.dp
    val listRowMinHeight: Dp = LIST_ROW_MIN_HEIGHT_DP.dp
    val markerCorner: Dp = MARKER_CORNER_DP.dp
    val markerPadding: PaddingValues = PaddingValues(
        horizontal = MARKER_HORIZONTAL_PADDING_DP.dp,
        vertical = MARKER_VERTICAL_PADDING_DP.dp,
    )
}
