package com.ddiary.ui.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChartViewportTest {
    @Test
    fun spansCarryTheirMillisecondLengths() {
        assertEquals(10_800_000L, ChartSpan.THREE_HOURS.millis)
        assertEquals(21_600_000L, ChartSpan.SIX_HOURS.millis)
        assertEquals(86_400_000L, ChartSpan.TWENTY_FOUR_HOURS.millis)
        assertEquals(259_200_000L, ChartSpan.THREE_DAYS.millis)
    }

    @Test
    fun endingAtReturnsTheWindowEndingAtNowForEverySpan() {
        val now = 1_767_000_000_000L

        for (span in ChartSpan.entries) {
            val viewport = ChartViewport.endingAt(now, span)

            assertEquals(now - span.millis, viewport.startUtcMs)
            assertEquals(now, viewport.endUtcMs)
            assertEquals(span.millis, viewport.spanMillis)
        }
    }

    @Test
    fun rejectsAnEmptyOrInvertedWindow() {
        assertFailsWith<IllegalArgumentException> { ChartViewport(2_000L, 2_000L) }
        assertFailsWith<IllegalArgumentException> { ChartViewport(2_000L, 1_000L) }
    }
}
