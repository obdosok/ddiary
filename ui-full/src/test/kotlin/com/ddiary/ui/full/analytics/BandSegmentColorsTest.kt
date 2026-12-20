package com.ddiary.ui.full.analytics

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.ddiary.ui.full.home.RangeColors
import kotlin.test.Test
import kotlin.test.assertEquals

class BandSegmentColorsTest {
    private val range = RangeColors.light(onSurface = Color.Black, dataGlucose = Color(0xFF123456))

    private val surface = Color(0xFFF0F0F0)

    @Test
    fun segmentsUseOnlyTheRangeColours() {
        val colors = bandSegmentColors(range, surface)

        assertEquals(range.high, colors.getValue(Band.VERY_HIGH))
        assertEquals(range.high.copy(alpha = 0.55f), colors.getValue(Band.HIGH))
        assertEquals(range.inTarget.copy(alpha = 0.30f).compositeOver(surface), colors.getValue(Band.IN_RANGE))
        assertEquals(range.low.copy(alpha = 0.55f), colors.getValue(Band.LOW))
        assertEquals(range.low, colors.getValue(Band.VERY_LOW))
    }
}
