package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartReadoutTest {
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.UK, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.UK,
    )

    @Test
    fun snapsToTheNearestReadingAndFormatsItsTimeAndValue() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val target = point(start + 200 * MINUTE_MS, 124.0)
        val points = listOf(
            point(start + 60 * MINUTE_MS, 100.0),
            target,
            point(start + 240 * MINUTE_MS, 140.0),
        )
        val geometry = geometry(viewport, points)

        val snapshot = chartReadoutAt(
            xInPlot = geometry.xFor(target.utcMs) + 8f,
            geometry = geometry,
            formatting = formatting,
            loLabel = "LO",
            hiLabel = "HI",
        )

        val result = requireNotNull(snapshot)
        assertEquals(target, result.point)
        assertEquals(geometry.xFor(target.utcMs), result.x)
        assertEquals("13:20", result.timeText)
        assertEquals("124\u00A0mg/dL", result.valueText)
    }

    @Test
    fun readsTheTimeFromTheReadingsOwnOffset() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.THREE_HOURS.millis)
        val target = point(start + 140 * MINUTE_MS, 124.0, offsetSeconds = 3_600)
        val geometry = geometry(viewport, listOf(target))

        val snapshot = chartReadoutAt(
            xInPlot = geometry.xFor(target.utcMs),
            geometry = geometry,
            formatting = formatting,
            loLabel = "LO",
            hiLabel = "HI",
        )

        assertEquals("13:20", requireNotNull(snapshot).timeText)
    }

    @Test
    fun loAndHiReadoutsShowLabelsInsteadOfNumbers() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.THREE_HOURS.millis)
        val low = point(start + 60 * MINUTE_MS, 40.0, status = GlucosePlausibilityStatus.LO)
        val high = point(start + 120 * MINUTE_MS, 400.0, status = GlucosePlausibilityStatus.HI)
        val geometry = geometry(viewport, listOf(low, high))

        val lowSnapshot = chartReadoutAt(
            xInPlot = geometry.xFor(low.utcMs),
            geometry = geometry,
            formatting = formatting,
            loLabel = "LO",
            hiLabel = "HI",
        )
        val highSnapshot = chartReadoutAt(
            xInPlot = geometry.xFor(high.utcMs),
            geometry = geometry,
            formatting = formatting,
            loLabel = "LO",
            hiLabel = "HI",
        )

        assertEquals("LO", requireNotNull(lowSnapshot).valueText)
        assertEquals("HI", requireNotNull(highSnapshot).valueText)
    }

    @Test
    fun noReadingsGiveNoReadout() {
        val start = utc(2026, 12, 15, 10, 0)
        val geometry = geometry(
            ChartViewport(start, start + ChartSpan.THREE_HOURS.millis),
            emptyList(),
        )

        assertNull(
            chartReadoutAt(
                xInPlot = 10f,
                geometry = geometry,
                formatting = formatting,
                loLabel = "LO",
                hiLabel = "HI",
            ),
        )
    }

    @Test
    fun theReadoutLabelStaysInsideTheChartAtTheRightEdge() {
        val labelX = chartReadoutLabelX(
            anchorX = 296f,
            gapPx = 4f,
            labelWidthPx = 80,
            chartWidthPx = 300,
        )

        assertEquals(220, labelX)
        assertTrue(labelX + 80 <= 300)
    }

    @Test
    fun theReadoutLabelClampsAgainstTheLeftEdge() {
        val labelX = chartReadoutLabelX(
            anchorX = -20f,
            gapPx = 4f,
            labelWidthPx = 80,
            chartWidthPx = 300,
        )

        assertEquals(0, labelX)
    }

    @Test
    fun theReadoutLabelStaysInsideTheChartWithALargeFontScale() {
        val labelX = chartReadoutLabelX(
            anchorX = 290f,
            gapPx = 8f,
            labelWidthPx = 220,
            chartWidthPx = 300,
        )

        assertEquals(80, labelX)
        assertTrue(labelX + 220 <= 300)
    }

    private fun geometry(viewport: ChartViewport, points: List<ChartPoint>): ChartGeometry =
        ChartGeometry(
            size = ChartSize(width = 300f, height = 200f),
            viewport = viewport,
            points = points,
            formatting = formatting,
            offsetSecondsAt = { 0 },
        )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        offsetSeconds: Int = 0,
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = offsetSeconds,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = "local_companion",
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
