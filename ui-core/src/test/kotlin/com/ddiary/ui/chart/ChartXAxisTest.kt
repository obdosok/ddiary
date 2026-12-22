package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChartXAxisTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun theTickStepFollowsTheSpan() {
        val start = utc(2026, 12, 15, 10, 0)
        fun stepMinutes(spanHours: Double): Long {
            val ticks = axes(ChartViewport(start, start + (spanHours * HOUR_MS).toLong())).xTicks.map { it.utcMs }
            return (ticks[1] - ticks[0]) / MINUTE_MS
        }

        assertEquals(30L, stepMinutes(1.0))
        assertEquals(30L, stepMinutes(2.0))
        assertEquals(60L, stepMinutes(2.5))
        assertEquals(60L, stepMinutes(8.0))
        assertEquals(120L, stepMinutes(8.5))
        assertEquals(120L, stepMinutes(14.0))
        assertEquals(360L, stepMinutes(14.5))
        assertEquals(360L, stepMinutes(30.0))
        val dates = axes(ChartViewport(start, start + 31 * HOUR_MS)).xTicks.map { it.utcMs }
        assertEquals(listOf(utc(2026, 12, 16, 0, 0)), dates)
    }

    @Test
    fun aSpringForwardDayKeepsLocalWallTicksWithoutDuplicates() {
        val zone = ZoneId.of("Europe/Warsaw")
        val offsetAt = { utcMs: Long -> zone.rules.getOffset(Instant.ofEpochMilli(utcMs)).totalSeconds }
        val start = utc(2026, 3, 28, 23, 0)

        val ticks = axes(ChartViewport(start, start + 12 * HOUR_MS), offsetAt).xTicks.map { it.utcMs }

        assertEquals(
            listOf(
                utc(2026, 3, 28, 23, 0),
                utc(2026, 3, 29, 1, 0),
                utc(2026, 3, 29, 2, 0),
                utc(2026, 3, 29, 4, 0),
                utc(2026, 3, 29, 6, 0),
                utc(2026, 3, 29, 8, 0),
                utc(2026, 3, 29, 10, 0),
            ),
            ticks,
        )
    }

    @Test
    fun aLabelCrossingThePlotEdgeOrTouchingItsNeighbourIsLeftOut() {
        val ticks = listOf(
            ChartAxes.XTick(1L, "a", x = 10f),
            ChartAxes.XTick(2L, "b", x = 50f),
            ChartAxes.XTick(3L, "c", x = 70f),
            ChartAxes.XTick(4L, "d", x = 130f),
            ChartAxes.XTick(5L, "e", x = 195f),
        )

        val kept = thinXTickLabels(ticks, widthOf = { 40f }, plotWidth = 200f, gapPx = 4f)

        assertEquals(listOf(2L, 4L), kept.map { it.utcMs })
    }

    @Test
    fun hourLinesAreFainterThanTheValueGridlinesAndTheMidnightLineIsStrongerThanHourLines() {
        for (grid in listOf(Color(0xFFCAC4D0), Color(0xFF49454F))) {
            val hour = chartHourLineColor(grid)
            val midnight = chartMidnightLineColor(grid)

            assertTrue(hour.alpha < grid.alpha)
            assertTrue(midnight.alpha > hour.alpha)
            assertEquals(grid.red, hour.red)
        }
    }

    private fun axes(viewport: ChartViewport, offsetAt: (Long) -> Int = { 0 }) = ChartAxes(
        size = ChartSize(width = 300f, height = 200f),
        viewport = viewport,
        points = emptyList(),
        formatting = ChartFormatting(unit = DisplayUnit.MG_DL, formatter = formatter, locale = Locale.ENGLISH),
        offsetSecondsAt = offsetAt,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 3_600_000L
    }
}
