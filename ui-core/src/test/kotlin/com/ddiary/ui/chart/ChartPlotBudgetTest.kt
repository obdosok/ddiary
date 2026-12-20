package com.ddiary.ui.chart

import androidx.compose.ui.unit.Density
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChartPlotBudgetTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    private fun plotHeightDp(fontScale: Float, bandPresent: Boolean): Float {
        val density = Density(density = 1f, fontScale = fontScale)
        val gutters = chartGutters(density, bandPresent)
        return chartCanvasMinHeightDp(bandPresent) - gutters.top - gutters.bottom
    }

    @Test
    fun canvasMinimumGrowsByTheBandHeightOnlyWhenTheBandIsPresent() {
        assertEquals(160, chartCanvasMinHeightDp(bandPresent = false))
        assertEquals(200, chartCanvasMinHeightDp(bandPresent = true))
    }

    @Test
    fun glucosePlotKeepsAtLeast124DpAtFontScaleOneWithAndWithoutTheBand() {
        assertTrue(plotHeightDp(1f, bandPresent = false) >= 124f)
        assertTrue(plotHeightDp(1f, bandPresent = true) >= 124f)
    }

    @Test
    fun plotHeightAtLargerFontScalesIsReportedNotTuned() {
        val without = plotHeightDp(2f, bandPresent = false)
        val with = plotHeightDp(2f, bandPresent = true)
        assertEquals(without, with, 0.001f)
        assertTrue(plotHeightDp(1.3f, bandPresent = true) < plotHeightDp(1f, bandPresent = true))
    }

    @Test
    fun labelTwentyFiveDpFromThePreviousOneIsDropped() {
        val kept = thinYTickLabels(listOf(tick(50.0, 200f), tick(100.0, 175f)), dp1)

        assertEquals(listOf(50.0), kept.map { it.mgDl })
    }

    @Test
    fun labelTwentySixDpFromThePreviousOneIsKept() {
        val kept = thinYTickLabels(listOf(tick(50.0, 200f), tick(100.0, 174f)), dp1)

        assertEquals(listOf(50.0, 100.0), kept.map { it.mgDl })
    }

    @Test
    fun thinningKeepsTheLowestLabelAndWorksFromTheLowestValueUp() {
        val ticks = listOf(tick(250.0, 0f), tick(200.0, 10f), tick(50.0, 100f), tick(100.0, 90f))

        val kept = thinYTickLabels(ticks, dp1)

        assertEquals(listOf(50.0, 200.0), kept.map { it.mgDl })
    }

    @Test
    fun largeRangeOnTheShortPlotLeavesNoTwoLabelsCloserThan26Dp() {
        val geometry = ChartGeometry(
            size = ChartSize(width = 300f, height = 124f),
            viewport = ChartViewport(0L, 6 * 3_600_000L),
            points = listOf(
                ChartPoint(
                    utcMs = 1_000L,
                    offsetSeconds = 0,
                    value = GlucoseValue.fromMgDl(350.0),
                    status = GlucosePlausibilityStatus.OK,
                    strand = "libre_ble",
                    isManual = false,
                ),
            ),
            formatting = ChartFormatting(DisplayUnit.MG_DL, formatter, Locale.ENGLISH),
            offsetSecondsAt = { 0 },
        )

        val kept = thinYTickLabels(geometry.axes.yTicks, dp1)

        assertTrue(geometry.axes.yTicks.size > kept.size, "the raw ticks overlapped")
        kept.sortedBy { it.y }.zipWithNext().forEach { (a, b) ->
            assertTrue(b.y - a.y >= 26f, "labels ${a.mgDl} and ${b.mgDl} are ${b.y - a.y} px apart")
        }
    }

    private val dp1 = Density(density = 1f)

    private fun tick(mgDl: Double, y: Float) = ChartAxes.YTick(mgDl, mgDl.toInt().toString(), y)
}
