package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class ChartSummaryValuesTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun loAndHiReadingsAreNeverUsedAsNumbers() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val points = listOf(
            point(start + 10 * MINUTE_MS, 100.0),
            point(start + 20 * MINUTE_MS, 150.0),
            point(start + 30 * MINUTE_MS, 120.0),
            point(start + 40 * MINUTE_MS, 40.0, GlucosePlausibilityStatus.LO),
            point(start + 50 * MINUTE_MS, 400.0, GlucosePlausibilityStatus.HI),
        )

        val values = chartSummaryValues(points, viewport, formatting(DisplayUnit.MG_DL))

        assertEquals("120", values.latest)
        assertEquals("100", values.lowest)
        assertEquals("150", values.highest)
        assertEquals("mg/dL", values.unit)
    }

    @Test
    fun noNumericReadingsUseTheEmDashPlaceholder() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)

        val empty = chartSummaryValues(emptyList(), viewport, formatting(DisplayUnit.MG_DL))
        assertEquals("\u2014", empty.latest)
        assertEquals("\u2014", empty.lowest)
        assertEquals("\u2014", empty.highest)

        val onlyLoHi = chartSummaryValues(
            listOf(
                point(start + 10 * MINUTE_MS, 40.0, GlucosePlausibilityStatus.LO),
                point(start + 20 * MINUTE_MS, 400.0, GlucosePlausibilityStatus.HI),
            ),
            viewport,
            formatting(DisplayUnit.MG_DL),
        )
        assertEquals("\u2014", onlyLoHi.latest)
        assertEquals("\u2014", onlyLoHi.lowest)
        assertEquals("\u2014", onlyLoHi.highest)
    }

    @Test
    fun mmolLFormattingUsesOneDecimalAndTheMmolUnit() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val points = listOf(point(start + 10 * MINUTE_MS, 124.0))

        val values = chartSummaryValues(points, viewport, formatting(DisplayUnit.MMOL_L))

        assertEquals("6.9", values.latest)
        assertEquals("6.9", values.lowest)
        assertEquals("6.9", values.highest)
        assertEquals("mmol/L", values.unit)
    }

    @Test
    fun eventCountsCoverOnlyTheVisibleWindowAndCountFingersticksFromManualPoints() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val points = listOf(
            point(start + 10 * MINUTE_MS, 120.0, isManual = true),
            point(start + 20 * MINUTE_MS, 130.0, isManual = true),
            point(start + 30 * MINUTE_MS, 140.0, isManual = true, status = GlucosePlausibilityStatus.IMPLAUSIBLE),
            point(start + 7 * HOUR_MS, 150.0, isManual = true),
            point(start + 40 * MINUTE_MS, 125.0, isManual = false),
        )
        val events = listOf(
            event("bolus-start", start, ChartEventKind.BOLUS),
            event("bolus-end", start + ChartSpan.SIX_HOURS.millis, ChartEventKind.BOLUS),
            event("basal", start + HOUR_MS, ChartEventKind.BASAL),
            event("meal", start + 2 * HOUR_MS, ChartEventKind.MEAL),
            event("meal-after", start + ChartSpan.SIX_HOURS.millis + 1, ChartEventKind.MEAL),
            event("bolus-before", start - 1, ChartEventKind.BOLUS),
        )

        val counts = chartSummaryEventCounts(points, events, viewport)

        assertEquals(2, counts.boluses)
        assertEquals(1, counts.basalDoses)
        assertEquals(1, counts.meals)
        assertEquals(2, counts.fingersticks)
    }

    private fun event(id: String, utcMs: Long, kind: ChartEventKind): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = kind,
        dose = if (kind == ChartEventKind.MEAL) null else InsulinUnits(4.0),
        carbsGrams = if (kind == ChartEventKind.MEAL) 45.0 else null,
        mealText = if (kind == ChartEventKind.MEAL) "Lunch" else null,
    )

    private fun formatting(unit: DisplayUnit): ChartFormatting = ChartFormatting(
        unit = unit,
        formatter = formatter,
        locale = Locale.ENGLISH,
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        isManual: Boolean = false,
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = if (isManual) "manual" else "local_companion",
        isManual = isManual,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
