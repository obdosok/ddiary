package com.ddiary.ui.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartViewportTest {
    @Test
    fun spansCarryTheirMillisecondLengths() {
        assertEquals(10_800_000L, ChartSpan.THREE_HOURS.millis)
        assertEquals(21_600_000L, ChartSpan.SIX_HOURS.millis)
        assertEquals(86_400_000L, ChartSpan.TWENTY_FOUR_HOURS.millis)
        assertEquals(259_200_000L, ChartSpan.THREE_DAYS.millis)
    }

    @Test
    fun matchingFindsOnlyExactChipSpans() {
        assertEquals(ChartSpan.THREE_HOURS, ChartSpan.matching(3 * HOUR_MS))
        assertEquals(ChartSpan.THREE_DAYS, ChartSpan.matching(3 * DAY_MS))
        assertNull(ChartSpan.matching(4 * HOUR_MS))
    }

    @Test
    fun endingAtReturnsTheWindowEndingAtNowForEverySpan() {
        for (span in ChartSpan.entries) {
            val viewport = ChartViewport.endingAt(NOW, span)

            assertEquals(NOW - span.millis, viewport.startUtcMs)
            assertEquals(NOW, viewport.endUtcMs)
            assertEquals(span.millis, viewport.spanMillis)
        }
    }

    @Test
    fun endingAtAcceptsAnArbitraryZoomedSpan() {
        val viewport = ChartViewport.endingAt(NOW, 4 * HOUR_MS)

        assertEquals(NOW - 4 * HOUR_MS, viewport.startUtcMs)
        assertEquals(NOW, viewport.endUtcMs)
    }

    @Test
    fun rejectsAnEmptyOrInvertedWindow() {
        assertFailsWith<IllegalArgumentException> { ChartViewport(2_000L, 2_000L) }
        assertFailsWith<IllegalArgumentException> { ChartViewport(2_000L, 1_000L) }
    }

    @Test
    fun panByShiftsTheWindowAndStopsAtNow() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)

        val earlier = viewport.panBy(-2 * HOUR_MS, NOW)
        assertEquals(NOW - 8 * HOUR_MS, earlier.startUtcMs)
        assertEquals(NOW - 2 * HOUR_MS, earlier.endUtcMs)

        val atNow = viewport.panBy(3 * HOUR_MS, NOW)
        assertEquals(viewport, atNow)
    }

    @Test
    fun panByStopsAtTheOldestLoadedDay() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)

        val atOldest = viewport.panBy(-100 * HOUR_MS, NOW)

        assertEquals(NOW - 3 * DAY_MS, atOldest.startUtcMs)
        assertEquals(NOW - 3 * DAY_MS + 6 * HOUR_MS, atOldest.endUtcMs)
        assertEquals(atOldest, atOldest.panBy(-HOUR_MS, NOW))
    }

    @Test
    fun zoomByClampsTheSpanBetweenOneHourAndThreeDays() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)

        val zoomedIn = viewport.zoomBy(0.01, NOW, NOW)
        assertEquals(HOUR_MS, zoomedIn.spanMillis)
        assertEquals(NOW, zoomedIn.endUtcMs)
        assertEquals(NOW - HOUR_MS, zoomedIn.startUtcMs)

        val zoomedOut = viewport.zoomBy(1_000.0, NOW, NOW)
        assertEquals(3 * DAY_MS, zoomedOut.spanMillis)
        assertEquals(NOW - 3 * DAY_MS, zoomedOut.startUtcMs)
        assertEquals(NOW, zoomedOut.endUtcMs)
    }

    @Test
    fun zoomByKeepsTheAnchorAtTheSameFractionOfTheWindow() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)
        val anchor = NOW - 2 * HOUR_MS

        val zoomed = viewport.zoomBy(0.5, anchor, NOW)

        assertEquals(3 * HOUR_MS, zoomed.spanMillis)
        assertEquals(NOW - 4 * HOUR_MS, zoomed.startUtcMs)
        assertEquals(NOW - HOUR_MS, zoomed.endUtcMs)
        val fractionBefore = (anchor - viewport.startUtcMs).toDouble() / viewport.spanMillis
        val fractionAfter = (anchor - zoomed.startUtcMs).toDouble() / zoomed.spanMillis
        assertEquals(fractionBefore, fractionAfter, TOLERANCE)
    }

    @Test
    fun zoomByStopsAtNowWhenZoomingOutAroundAnInteriorAnchor() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)

        val zoomed = viewport.zoomBy(2.0, NOW - 3 * HOUR_MS, NOW)

        assertEquals(12 * HOUR_MS, zoomed.spanMillis)
        assertEquals(NOW - 12 * HOUR_MS, zoomed.startUtcMs)
        assertEquals(NOW, zoomed.endUtcMs)
    }

    @Test
    fun zoomByRejectsNonPositiveOrNonFiniteFactors() {
        val viewport = ChartViewport.endingAt(NOW, ChartSpan.SIX_HOURS)

        assertFailsWith<IllegalArgumentException> { viewport.zoomBy(0.0, NOW, NOW) }
        assertFailsWith<IllegalArgumentException> { viewport.zoomBy(-1.0, NOW, NOW) }
        assertFailsWith<IllegalArgumentException> { viewport.zoomBy(Double.NaN, NOW, NOW) }
        assertFailsWith<IllegalArgumentException> { viewport.zoomBy(Double.POSITIVE_INFINITY, NOW, NOW) }
    }

    @Test
    fun panByAndZoomByClampToAJumpedThreeDayRange() {
        val jumpedDay = NOW - 10 * DAY_MS
        val loaded = ChartLoadedRange(jumpedDay - DAY_MS, jumpedDay + 2 * DAY_MS)
        val viewport = ChartViewport.day(jumpedDay, jumpedDay + DAY_MS)

        val earlier = viewport.panBy(-5 * DAY_MS, loaded)
        assertEquals(loaded.fromUtcMs, earlier.startUtcMs)
        assertEquals(loaded.fromUtcMs + DAY_MS, earlier.endUtcMs)

        val later = viewport.panBy(5 * DAY_MS, loaded)
        assertEquals(loaded.toUtcMs, later.endUtcMs)
        assertEquals(loaded.toUtcMs - DAY_MS, later.startUtcMs)

        val zoomed = viewport.zoomBy(2.0, jumpedDay + 12 * HOUR_MS, loaded)
        assertEquals(2 * DAY_MS, zoomed.spanMillis)
        assertTrue(zoomed.startUtcMs >= loaded.fromUtcMs)
        assertTrue(zoomed.endUtcMs <= loaded.toUtcMs)
    }

    @Test
    fun dayAndCentredOnBuildTheRequestedWindows() {
        val day = ChartViewport.day(NOW, NOW + DAY_MS)
        assertEquals(DAY_MS, day.spanMillis)
        assertEquals(NOW, day.startUtcMs)
        assertEquals(NOW + DAY_MS, day.endUtcMs)

        val centred = ChartViewport.centredOn(NOW + 12 * HOUR_MS, 6 * HOUR_MS)
        assertEquals(NOW + 9 * HOUR_MS, centred.startUtcMs)
        assertEquals(NOW + 15 * HOUR_MS, centred.endUtcMs)

        val loaded = ChartLoadedRange(NOW, NOW + DAY_MS)
        val clamped = ChartViewport.centredOn(NOW + 1 * HOUR_MS, 6 * HOUR_MS, loaded)
        assertEquals(NOW, clamped.startUtcMs)
        assertEquals(NOW + 6 * HOUR_MS, clamped.endUtcMs)
    }

    @Test
    fun loadedRangeRejectsAnEmptyOrInvertedRange() {
        assertFailsWith<IllegalArgumentException> { ChartLoadedRange(1_000L, 1_000L) }
        assertFailsWith<IllegalArgumentException> { ChartLoadedRange(2_000L, 1_000L) }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val NOW = 1_767_000_000_000L
        const val TOLERANCE = 1e-9
    }
}
