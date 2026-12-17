package com.ddiary.ui.full.home

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class RangeColorsTest {
    @Test
    fun lightUsesTheDesignSystemTokens() {
        val onSurface = Color(0xFF1B1D1F)
        val dataGlucose = Color(0xFF2B3036)

        val colors = RangeColors.light(onSurface = onSurface, dataGlucose = dataGlucose)

        assertEquals(Color(0xFFEC4647), colors.low)
        assertEquals(Color(0xFFF2A600), colors.high)
        assertEquals(dataGlucose, colors.inTarget)
        assertEquals(onSurface.copy(alpha = 0.06f), colors.targetBand)
    }

    @Test
    fun darkUsesTheDesignSystemTokens() {
        val onSurface = Color(0xFFE6E8EA)
        val dataGlucose = Color(0xFFE6E8EA)

        val colors = RangeColors.dark(onSurface = onSurface, dataGlucose = dataGlucose)

        assertEquals(Color(0xFFE5484D), colors.low)
        assertEquals(Color(0xFFC98E0A), colors.high)
        assertEquals(dataGlucose, colors.inTarget)
        assertEquals(onSurface.copy(alpha = 0.08f), colors.targetBand)
    }
}
