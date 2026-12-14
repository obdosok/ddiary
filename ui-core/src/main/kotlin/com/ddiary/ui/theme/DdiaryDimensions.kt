package com.ddiary.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val SPACE_1_DP = 4
private const val SPACE_2_DP = 8
private const val SPACE_3_DP = 12
private const val SPACE_4_DP = 16
private const val SPACE_6_DP = 24
private const val SPACE_8_DP = 32
private const val MIN_TOUCH_TARGET_DP = 48
private const val PRIMARY_ACTION_HEIGHT_DP = 56
private const val LIST_ROW_MIN_HEIGHT_DP = 56
private const val SMALL_SHAPE_DP = 8
private const val MEDIUM_SHAPE_DP = 12
private const val EXTRA_LARGE_SHAPE_DP = 28

/** Spacing and touch-target tokens (design system section 4, docs/specs/0006-ui-core.md). */
object DdiaryDimensions {
    val space1: Dp = SPACE_1_DP.dp
    val space2: Dp = SPACE_2_DP.dp
    val space3: Dp = SPACE_3_DP.dp
    val space4: Dp = SPACE_4_DP.dp
    val space6: Dp = SPACE_6_DP.dp
    val space8: Dp = SPACE_8_DP.dp
    val screenPadding: Dp = space4
    val sectionGap: Dp = space6
    val tileGap: Dp = space2
    val minTouchTarget: Dp = MIN_TOUCH_TARGET_DP.dp
    val primaryActionHeight: Dp = PRIMARY_ACTION_HEIGHT_DP.dp
    val listRowMinHeight: Dp = LIST_ROW_MIN_HEIGHT_DP.dp
}

/** Shape tokens of design system section 4, exposed to screens through `MaterialTheme.shapes`. */
internal object DdiaryShapes {
    val small: CornerBasedShape = RoundedCornerShape(SMALL_SHAPE_DP.dp)
    val medium: CornerBasedShape = RoundedCornerShape(MEDIUM_SHAPE_DP.dp)
    val extraLarge: CornerBasedShape = RoundedCornerShape(EXTRA_LARGE_SHAPE_DP.dp)

    val materialShapes: Shapes = Shapes().copy(
        small = small,
        medium = medium,
        extraLarge = extraLarge,
    )
}
