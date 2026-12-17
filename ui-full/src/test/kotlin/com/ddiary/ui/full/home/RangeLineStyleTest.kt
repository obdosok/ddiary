package com.ddiary.ui.full.home

import androidx.compose.ui.graphics.Color
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.TargetRange
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.extension.ChartLineStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class RangeLineStyleTest {
    private val colors = RangeColors(
        low = Color.Red,
        high = Color.Yellow,
        inTarget = Color.DarkGray,
        targetBand = Color.Gray,
    )
    private val range = TargetRange.DEFAULT

    @Test
    fun belowRangeUsesTheLowColourAndThirtyPercentThickerLine() {
        assertEquals(
            ChartLineStyle(color = colors.low, widthScale = 1.3f),
            rangeLineStyle(range, colors)(point(69.0)),
        )
    }

    @Test
    fun aboveRangeUsesTheHighColourAndThirtyPercentThickerLine() {
        assertEquals(
            ChartLineStyle(color = colors.high, widthScale = 1.3f),
            rangeLineStyle(range, colors)(point(181.0)),
        )
    }

    @Test
    fun inRangeUsesNeutralInkAtTheBaseWidth() {
        assertEquals(
            ChartLineStyle(color = colors.inTarget, widthScale = 1f),
            rangeLineStyle(range, colors)(point(100.0)),
        )
    }

    @Test
    fun bothBoundsAreInclusive() {
        val styler = rangeLineStyle(range, colors)

        assertEquals(ChartLineStyle(colors.inTarget, 1f), styler(point(70.0)))
        assertEquals(ChartLineStyle(colors.inTarget, 1f), styler(point(180.0)))
    }

    @Test
    fun loIsBelowAndHiIsAbove() {
        val styler = rangeLineStyle(range, colors)

        assertEquals(
            ChartLineStyle(colors.low, 1.3f),
            styler(point(100.0, GlucosePlausibilityStatus.LO)),
        )
        assertEquals(
            ChartLineStyle(colors.high, 1.3f),
            styler(point(100.0, GlucosePlausibilityStatus.HI)),
        )
    }

    private fun point(
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): ChartPoint = ChartPoint(
        utcMs = 1_000L,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = "cgm",
    )
}
