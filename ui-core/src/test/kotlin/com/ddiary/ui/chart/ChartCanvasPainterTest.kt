package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.extension.ChartLineStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ChartCanvasPainterTest {
    @Test
    fun widthScaleMultipliesTheBaseLineWidthForEachSegment() {
        val style = ChartLineStyle(color = Color.Red, widthScale = 1.3f)

        assertEquals(2f * 1.3f, chartLineWidth(baseWidthPx = 2f, style = style), 0.0001f)
    }

    @Test
    fun theNeutralDefaultWidthScaleKeepsTheBaseLineWidth() {
        assertEquals(2f, chartLineWidth(baseWidthPx = 2f, style = ChartLineStyle(Color.Red)), 0.0001f)
    }

    @Test
    fun outOfRangeFingerstickUsesTheNeutralMarkAndNormalFingerstickKeepsItsDataColour() {
        val palette = palette()

        val outOfRange = manualPointMark(GlucosePlausibilityStatus.OUT_OF_RANGE, palette)
        val normal = manualPointMark(GlucosePlausibilityStatus.OK, palette)

        assertEquals(palette.neutralContainerColor, outOfRange.fillColor)
        assertEquals(palette.neutralColor, outOfRange.strokeColor)
        assertNotEquals(palette.fingerstickColor, outOfRange.strokeColor)
        assertEquals(palette.surfaceColor, normal.fillColor)
        assertEquals(palette.fingerstickColor, normal.strokeColor)
    }

    private fun palette(): ChartCanvasPalette = ChartCanvasPalette(
        lineColor = Color.Blue,
        fingerstickColor = Color.Magenta,
        insulinColor = Color.Cyan,
        mealColor = Color.Green,
        gridColor = Color.LightGray,
        surfaceColor = Color.White,
        neutralColor = Color.DarkGray,
        neutralContainerColor = Color.Gray,
    )
}
