package com.ddiary.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class DdiaryDimensionsTest {
    @Test
    fun spacingGridMatchesDesignSystemSection4() {
        assertEquals(4.dp, DdiaryDimensions.space1)
        assertEquals(8.dp, DdiaryDimensions.space2)
        assertEquals(12.dp, DdiaryDimensions.space3)
        assertEquals(16.dp, DdiaryDimensions.space4)
        assertEquals(24.dp, DdiaryDimensions.space6)
        assertEquals(32.dp, DdiaryDimensions.space8)
    }

    @Test
    fun screenSectionAndTileSpacingMatchDesignSystemSection4() {
        assertEquals(16.dp, DdiaryDimensions.screenPadding)
        assertEquals(24.dp, DdiaryDimensions.sectionGap)
        assertEquals(8.dp, DdiaryDimensions.tileGap)
    }

    @Test
    fun touchTargetsMatchDesignSystemSection4() {
        assertEquals(48.dp, DdiaryDimensions.minTouchTarget)
        assertEquals(56.dp, DdiaryDimensions.primaryActionHeight)
    }

    @Test
    fun shapeTokensMatchDesignSystemSection4() {
        assertEquals(RoundedCornerShape(8.dp), DdiaryShapes.small)
        assertEquals(RoundedCornerShape(12.dp), DdiaryShapes.medium)
        assertEquals(RoundedCornerShape(28.dp), DdiaryShapes.extraLarge)
    }

    @Test
    fun materialShapesUseTheDesignSystemShapeTokens() {
        val expected = Shapes().copy(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(28.dp),
        )
        assertEquals(expected, DdiaryShapes.materialShapes)
    }
}
