package com.ddiary.ui.full.home

import androidx.compose.ui.geometry.Rect
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.TargetRange
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartSize
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RangeBandLayerTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun bandCoversTheFullWidthBetweenTheHighAndLowBounds() {
        val geometry = geometry()

        val rect = rangeBandRect(geometry, TargetRange.DEFAULT)

        assertEquals(
            Rect(
                left = 0f,
                top = geometry.yFor(TargetRange.DEFAULT.high.mgDl),
                right = 300f,
                bottom = geometry.yFor(TargetRange.DEFAULT.low.mgDl),
            ),
            rect,
        )
        assertTrue(rect.top < rect.bottom)
    }

    @Test
    fun bandClampsToTheChartAreaWhenBoundsFallOutside() {
        val geometry = geometry()
        val range = TargetRange(
            low = GlucoseValue.fromMgDl(30.0),
            high = GlucoseValue.fromMgDl(500.0),
        )

        val rect = rangeBandRect(geometry, range)

        assertEquals(Rect(left = 0f, top = 0f, right = 300f, bottom = 260f), rect)
    }

    private fun geometry(): ChartGeometry = ChartGeometry(
        size = ChartSize(width = 300f, height = 260f),
        viewport = ChartViewport(startUtcMs = 0L, endUtcMs = 3_600_000L),
        points = emptyList(),
        formatting = ChartFormatting(unit = DisplayUnit.MG_DL, formatter = formatter, locale = Locale.ENGLISH),
        offsetSecondsAt = { 0 },
    )
}
