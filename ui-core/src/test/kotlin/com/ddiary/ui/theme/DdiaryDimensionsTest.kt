package com.ddiary.ui.theme

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class DdiaryDimensionsTest {
    @Test
    fun exposesEveryDimensionTokenFromTheModuleSpec() {
        assertEquals(48.dp, DdiaryDimensions.minTouchTarget)
        assertEquals(16.dp, DdiaryDimensions.screenPadding)
        assertEquals(24.dp, DdiaryDimensions.sectionSpacing)
        assertEquals(16.dp, DdiaryDimensions.fieldSpacing)
        assertEquals(56.dp, DdiaryDimensions.listRowMinHeight)
        assertEquals(8.dp, DdiaryDimensions.markerCorner)
        assertEquals(8.dp, DdiaryDimensions.markerPadding.calculateLeftPadding(LayoutDirection.Ltr))
        assertEquals(8.dp, DdiaryDimensions.markerPadding.calculateRightPadding(LayoutDirection.Ltr))
        assertEquals(4.dp, DdiaryDimensions.markerPadding.calculateTopPadding())
        assertEquals(4.dp, DdiaryDimensions.markerPadding.calculateBottomPadding())
    }
}
