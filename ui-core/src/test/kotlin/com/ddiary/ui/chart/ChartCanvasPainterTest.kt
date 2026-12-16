package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color
import com.ddiary.ui.extension.ChartLineStyle
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
