package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.assertTrue

/** Asserts the touch bounds, which Material enlarges to the minimum interactive size for a small chip. */
internal fun SemanticsNodeInteraction.assertTouchBoundsAtLeast(minimum: Dp = 48.dp): SemanticsNodeInteraction {
    val node = fetchSemanticsNode()
    val density = node.layoutInfo.density
    val minimumPx = minimum.value * density.density
    val bounds = node.touchBoundsInRoot
    assertTrue(bounds.height + TOLERANCE_PX >= minimumPx, "touch height ${bounds.height} px < $minimumPx px")
    assertTrue(bounds.width + TOLERANCE_PX >= minimumPx, "touch width ${bounds.width} px < $minimumPx px")
    return this
}

private const val TOLERANCE_PX = 1f
