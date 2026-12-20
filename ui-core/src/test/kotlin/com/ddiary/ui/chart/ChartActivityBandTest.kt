package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartActivityBandTest {
    private val start = 36 * HOUR_MS
    private val viewport = ChartViewport(start, start + 6 * HOUR_MS)

    @Test
    fun theBandIsAbsentWhenTheLoadedRangeHasNoActivityAtAll() {
        assertNull(chartActivityBand(ChartActivityData(), viewport))
    }

    @Test
    fun theBandStaysWhenOnlyTheVisibleWindowIsEmpty() {
        val outside = ChartActivityData(samples = listOf(hr(start - HOUR_MS, 80.0)))

        val band = assertNotNull(chartActivityBand(outside, viewport))

        assertTrue(band.strands.isEmpty())
        assertTrue(band.spans.isEmpty())
        assertEquals(ChartActivityScale.HEART_RATE, band.scale)
        assertNull(band.lowestValue)
    }

    @Test
    fun theBandIsPresentForSessionsAlone() {
        val data = ChartActivityData(sessions = listOf(session("s", start + HOUR_MS, start + 2 * HOUR_MS)))

        assertEquals(1, assertNotNull(chartActivityBand(data, viewport)).spans.size)
    }

    @Test
    fun heartRateMapsOnTheFixedFortyToOneEightyScale() {
        assertEquals(0f, heartRateY(40.0))
        assertEquals(1f, heartRateY(180.0))
        assertEquals(0.5f, heartRateY(110.0))
        assertTrue(heartRateY(100.0) < heartRateY(120.0))
    }

    @Test
    fun heartRateOutsideTheScaleIsClampedToTheEdges() {
        assertEquals(0f, heartRateY(39.0))
        assertEquals(0f, heartRateY(0.0))
        assertEquals(1f, heartRateY(181.0))
        assertEquals(1f, heartRateY(240.0))
    }

    @Test
    fun stepsMapOnTheFixedZeroToOneSixtyScaleAndClamp() {
        assertEquals(0f, stepsY(0.0))
        assertEquals(1f, stepsY(160.0))
        assertEquals(0.5f, stepsY(80.0))
        assertEquals(1f, stepsY(161.0))
    }

    @Test
    fun pointsSitAtTheirShareOfTheViewportWidth() {
        val data = ChartActivityData(samples = listOf(hr(start + 3 * HOUR_MS, 100.0)))

        val point = assertNotNull(chartActivityBand(data, viewport)).strands.single().single()

        assertEquals(0.5f, point.xFraction)
    }

    @Test
    fun twoPointsExactlyFiveMinutesApartStayJoined() {
        val strands = strandsOf(hr(start, 80.0), hr(start + 5 * MINUTE_MS, 82.0))

        assertEquals(listOf(2), strands.map { it.size })
    }

    @Test
    fun twoPointsMoreThanFiveMinutesApartAreSplit() {
        val justOver = strandsOf(hr(start, 80.0), hr(start + 5 * MINUTE_MS + 100, 82.0))
        val sixMinutes = strandsOf(hr(start, 80.0), hr(start + 6 * MINUTE_MS, 82.0))

        assertEquals(listOf(1, 1), justOver.map { it.size })
        assertEquals(listOf(1, 1), sixMinutes.map { it.size })
    }

    @Test
    fun theGapRuleAppliesBetweenEveryPairOfConsecutivePoints() {
        val strands = strandsOf(
            hr(start, 80.0),
            hr(start + MINUTE_MS, 81.0),
            hr(start + 20 * MINUTE_MS, 90.0),
            hr(start + 21 * MINUTE_MS, 91.0),
        )

        assertEquals(listOf(2, 2), strands.map { it.size })
    }

    @Test
    fun unsortedSamplesAreOrderedByTimeBeforeTheGapRule() {
        val strands = strandsOf(hr(start + 2 * MINUTE_MS, 82.0), hr(start, 80.0), hr(start + MINUTE_MS, 81.0))

        assertEquals(listOf(3), strands.map { it.size })
        assertEquals(strands.single().map { it.xFraction }.sorted(), strands.single().map { it.xFraction })
    }

    @Test
    fun heartRateWinsAndStepsAreNotDrawnWhenBothAreVisible() {
        val data = ChartActivityData(
            samples = listOf(
                hr(start, 80.0),
                hr(start + MINUTE_MS, 82.0),
                steps(start, 100.0),
                steps(start + MINUTE_MS, 90.0),
            ),
        )

        val band = assertNotNull(chartActivityBand(data, viewport))

        assertEquals(ChartActivityScale.HEART_RATE, band.scale)
        assertEquals(2, band.strands.sumOf { it.size })
        assertEquals(80, band.lowestValue)
        assertEquals(82, band.highestValue)
    }

    @Test
    fun stepsFillInWhenTheVisibleWindowHasNoHeartRate() {
        val data = ChartActivityData(samples = listOf(steps(start, 20.0), steps(start + MINUTE_MS, 140.0)))

        val band = assertNotNull(chartActivityBand(data, viewport))

        assertEquals(ChartActivityScale.STEPS, band.scale)
        assertEquals(listOf(0.125f, 0.875f), band.strands.single().map { it.yFraction })
        assertEquals(20, band.lowestValue)
        assertEquals(140, band.highestValue)
    }

    @Test
    fun theFallbackFollowsTheVisibleWindowNotTheLoadedRange() {
        val data = ChartActivityData(
            samples = listOf(
                hr(start + HOUR_MS, 90.0),
                steps(start + 10 * HOUR_MS, 50.0),
                steps(start + HOUR_MS, 30.0),
            ),
        )
        val early = ChartViewport(start, start + 2 * HOUR_MS)
        val late = ChartViewport(start + 9 * HOUR_MS, start + 11 * HOUR_MS)

        assertEquals(ChartActivityScale.HEART_RATE, assertNotNull(chartActivityBand(data, early)).scale)
        assertEquals(ChartActivityScale.STEPS, assertNotNull(chartActivityBand(data, late)).scale)
    }

    @Test
    fun heartRateOutsideTheViewportDoesNotSuppressVisibleSteps() {
        val data = ChartActivityData(samples = listOf(hr(start - HOUR_MS, 90.0), steps(start + HOUR_MS, 30.0)))

        assertEquals(ChartActivityScale.STEPS, assertNotNull(chartActivityBand(data, viewport)).scale)
    }

    @Test
    fun aSpanSitsBetweenItsStartAndEndFractions() {
        val data = ChartActivityData(sessions = listOf(session("run", start + HOUR_MS, start + 3 * HOUR_MS)))

        val span = assertNotNull(chartActivityBand(data, viewport)).spans.single()

        assertEquals(1f / 6f, span.startFraction, EPS)
        assertEquals(0.5f, span.endFraction, EPS)
    }

    @Test
    fun spansAreClippedToTheViewport() {
        val data = ChartActivityData(
            sessions = listOf(
                session("before", start - HOUR_MS, start + HOUR_MS),
                session("after", start + 5 * HOUR_MS, start + 8 * HOUR_MS),
                session("around", start - HOUR_MS, start + 9 * HOUR_MS),
            ),
        )

        val spans = assertNotNull(chartActivityBand(data, viewport)).spans.associateBy { it.session.id }

        assertEquals(0f, spans.getValue("before").startFraction)
        assertEquals(1f / 6f, spans.getValue("before").endFraction, EPS)
        assertEquals(5f / 6f, spans.getValue("after").startFraction, EPS)
        assertEquals(1f, spans.getValue("after").endFraction)
        assertEquals(0f, spans.getValue("around").startFraction)
        assertEquals(1f, spans.getValue("around").endFraction)
    }

    @Test
    fun sessionsOutsideTheViewportOrOnlyTouchingItAreNotSpans() {
        val data = ChartActivityData(
            sessions = listOf(
                session("ends-at-start", start - HOUR_MS, start),
                session("starts-at-end", viewport.endUtcMs, viewport.endUtcMs + HOUR_MS),
                session("far", start + 20 * HOUR_MS, start + 21 * HOUR_MS),
            ),
        )

        assertTrue(assertNotNull(chartActivityBand(data, viewport)).spans.isEmpty())
    }

    @Test
    fun zoomAndPanMoveTheSameSessionAlongTheStrip() {
        val data = ChartActivityData(sessions = listOf(session("run", start + 2 * HOUR_MS, start + 3 * HOUR_MS)))
        val zoomed = ChartViewport(start + HOUR_MS, start + 4 * HOUR_MS)
        val panned = ChartViewport(start + 2 * HOUR_MS, start + 8 * HOUR_MS)

        val inZoom = assertNotNull(chartActivityBand(data, zoomed)).spans.single()
        val inPan = assertNotNull(chartActivityBand(data, panned)).spans.single()

        assertEquals(1f / 3f, inZoom.startFraction, EPS)
        assertEquals(2f / 3f, inZoom.endFraction, EPS)
        assertEquals(0f, inPan.startFraction, EPS)
        assertEquals(1f / 6f, inPan.endFraction, EPS)
    }

    @Test
    fun spansAreOrderedByStartThenId() {
        val data = ChartActivityData(
            sessions = listOf(
                session("b", start + 2 * HOUR_MS, start + 3 * HOUR_MS),
                session("z", start + HOUR_MS, start + 2 * HOUR_MS),
                session("a", start + HOUR_MS, start + 2 * HOUR_MS),
            ),
        )

        val ids = assertNotNull(chartActivityBand(data, viewport)).spans.map { it.session.id }
        assertEquals(listOf("a", "z", "b"), ids)
    }

    private fun heartRateY(bpm: Double): Float =
        strandsOf(hr(start, bpm)).single().single().yFraction

    private fun stepsY(perMinute: Double): Float =
        strandsOf(steps(start, perMinute)).single().single().yFraction

    private fun strandsOf(vararg samples: ChartActivitySample): List<List<ChartActivityLinePoint>> =
        assertNotNull(chartActivityBand(ChartActivityData(samples = samples.toList()), viewport)).strands

    private fun hr(utcMs: Long, value: Double) = ChartActivitySample(ActivityMetric.HEART_RATE, utcMs, value)

    private fun steps(utcMs: Long, value: Double) = ChartActivitySample(ActivityMetric.STEPS, utcMs, value)

    private companion object {
        const val EPS = 0.0001f
    }
}

private const val HOUR_MS = 3_600_000L
private const val MINUTE_MS = 60_000L
