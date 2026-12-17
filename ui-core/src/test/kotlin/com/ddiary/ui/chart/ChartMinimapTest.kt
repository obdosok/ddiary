package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ChartMinimapTest {
    @Test
    fun utcMapsFractionsAcrossTheLoadedDays() {
        val loadedFrom = 1_767_000_000_000L
        val loadedTo = loadedFrom + 3 * DAY_MS

        assertEquals(loadedFrom, chartMinimapUtcMs(0f, loadedFrom, loadedTo))
        assertEquals(loadedFrom + DAY_MS + DAY_MS / 2, chartMinimapUtcMs(0.5f, loadedFrom, loadedTo))
        assertEquals(loadedTo, chartMinimapUtcMs(1f, loadedFrom, loadedTo))
    }

    @Test
    fun utcClampsFractionsOutsideTheStrip() {
        val loadedFrom = 1_767_000_000_000L
        val loadedTo = loadedFrom + 3 * DAY_MS

        assertEquals(loadedFrom, chartMinimapUtcMs(-0.5f, loadedFrom, loadedTo))
        assertEquals(loadedTo, chartMinimapUtcMs(1.5f, loadedFrom, loadedTo))
    }

    @Test
    fun fractionMapsTheViewportFrameAndClampsOutsideTheLoadedDays() {
        val loadedFrom = 1_767_000_000_000L
        val loadedTo = loadedFrom + 3 * DAY_MS

        assertEquals(0f, chartMinimapFraction(loadedFrom, loadedFrom, loadedTo))
        assertEquals(0.5f, chartMinimapFraction(loadedFrom + DAY_MS + DAY_MS / 2, loadedFrom, loadedTo))
        assertEquals(1f, chartMinimapFraction(loadedTo, loadedFrom, loadedTo))
        assertEquals(0f, chartMinimapFraction(loadedFrom - DAY_MS, loadedFrom, loadedTo))
        assertEquals(1f, chartMinimapFraction(loadedTo + DAY_MS, loadedFrom, loadedTo))
    }

    @Test
    fun rejectsAnEmptyLoadedRange() {
        val viewport = ChartViewport(1_000L, 2_000L)

        assertFailsWith<IllegalArgumentException> {
            ChartMinimapState(
                points = emptyList(),
                viewport = viewport,
                loadedFromUtcMs = 1_000L,
                loadedToUtcMs = 1_000L,
                formatting = ChartFormatting(
                    unit = DisplayUnit.MG_DL,
                    formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L")),
                    locale = Locale.ENGLISH,
                ),
                offsetSecondsAt = { 0 },
            )
        }
    }

    @Test
    fun aThreeHourGapDrawsNoConnectingSegment() {
        val loadedFrom = 1_767_000_000_000L
        val start = loadedFrom + DAY_MS
        val strands = chartLineStrands(
            points = listOf(
                point(start, 100.0),
                point(start + 3 * HOUR_MS, 140.0),
            ),
            fromUtcMs = loadedFrom,
            toUtcMs = loadedFrom + 3 * DAY_MS,
        )

        assertEquals(2, strands.size)
        assertTrue(strands.all { it.size == 1 })
    }

    @Test
    fun minimapLineUsesTheChartStrandRulesForLoHiAndManualReadings() {
        val loadedFrom = 1_767_000_000_000L
        val start = loadedFrom + DAY_MS
        val first = point(start, 100.0)
        val second = point(start + 5 * MINUTE_MS, 110.0)
        val strands = chartLineStrands(
            points = listOf(
                first,
                point(start + 2 * MINUTE_MS, 40.0, status = GlucosePlausibilityStatus.LO),
                point(start + 3 * MINUTE_MS, 150.0, status = GlucosePlausibilityStatus.HI),
                point(start + 4 * MINUTE_MS, 120.0, isManual = true),
                second,
            ),
            fromUtcMs = loadedFrom,
            toUtcMs = loadedFrom + 3 * DAY_MS,
        )

        assertEquals(listOf(listOf(first, second)), strands)
    }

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
        strand = "libre_ble",
        isManual = isManual,
    )

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
    }
}
