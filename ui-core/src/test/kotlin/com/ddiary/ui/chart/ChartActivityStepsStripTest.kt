package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartActivityStepsStripTest {
    private val start = 36 * HOUR_MS
    private val viewport = ChartViewport(start, start + 6 * HOUR_MS)

    @Test
    fun levelBoundsAre10And40And80() {
        assertNull(chartActivityStepLevel(9))
        assertEquals(ChartActivityStepLevel.LEVEL_1, chartActivityStepLevel(10))
        assertEquals(ChartActivityStepLevel.LEVEL_1, chartActivityStepLevel(39))
        assertEquals(ChartActivityStepLevel.LEVEL_2, chartActivityStepLevel(40))
        assertEquals(ChartActivityStepLevel.LEVEL_2, chartActivityStepLevel(79))
        assertEquals(ChartActivityStepLevel.LEVEL_3, chartActivityStepLevel(80))
        assertEquals(ChartActivityStepLevel.LEVEL_3, chartActivityStepLevel(500))
    }

    @Test
    fun thicknessAndAlphaBothRiseWithTheLevel() {
        val levels = ChartActivityStepLevel.entries
        assertEquals(listOf(2, 4, 6), levels.map { it.thicknessDp })
        assertEquals(listOf(0.35f, 0.65f, 1f), levels.map { it.alpha })
    }

    @Test
    fun theMeanCoversOnlyTheMinutesThatHaveASample() {
        val bin = start + 60 * MINUTE_MS
        val samples = listOf(steps(bin, 100.0), steps(bin + MINUTE_MS, 50.0), steps(bin + 4 * MINUTE_MS, 0.0))

        assertEquals(mapOf(bin to 50), chartActivityStepMeans(samples))
        assertEquals(mapOf(bin to 75), chartActivityStepMeans(samples.take(2)))
    }

    @Test
    fun binsAlignToFiveMinutesFromTheEpoch() {
        val inside = start + 60 * MINUTE_MS + 3 * MINUTE_MS
        val means = chartActivityStepMeans(listOf(steps(inside, 40.0), steps(inside + 2 * MINUTE_MS, 60.0)))

        assertEquals(setOf(start + 60 * MINUTE_MS, start + 65 * MINUTE_MS), means.keys)
    }

    @Test
    fun stepsCountOnlyAndHeartRateIsIgnored() {
        val means = chartActivityStepMeans(listOf(hr(start, 150.0), steps(start, 20.0)))

        assertEquals(mapOf(start to 20), means)
    }

    @Test
    fun theStripShowsTogetherWithHeartRate() {
        val band = band(hr(start + HOUR_MS, 90.0), steps(start + HOUR_MS, 85.0))

        val bin = band.stepsStrip.single()
        assertEquals(ChartActivityStepLevel.LEVEL_3, bin.level)
        assertEquals(85, bin.mean)
        assertEquals(85, band.highestStepsMean)
    }

    @Test
    fun noStripWithoutHeartRateTheStepsLineStays() {
        val band = band(steps(start + HOUR_MS, 85.0))

        assertEquals(ChartActivityScale.STEPS, band.scale)
        assertTrue(band.stepsStrip.isEmpty())
        assertNull(band.highestStepsMean)
        assertEquals(1, band.strands.size)
    }

    @Test
    fun noStripWithoutStepsOrBelowTen() {
        assertTrue(band(hr(start + HOUR_MS, 90.0)).stepsStrip.isEmpty())
        val quiet = band(hr(start + HOUR_MS, 90.0), steps(start + HOUR_MS, 9.0))
        assertTrue(quiet.stepsStrip.isEmpty())
        assertNull(quiet.highestStepsMean)
    }

    @Test
    fun heartRateOutsideTheWindowGivesNoStrip() {
        val band = band(hr(start - HOUR_MS, 90.0), steps(start + HOUR_MS, 85.0))

        assertTrue(band.stepsStrip.isEmpty())
    }

    @Test
    fun geometryFollowsZoomAndPanAndClipsToTheViewport() {
        val bin = start + 3 * HOUR_MS
        val data = ChartActivityData(samples = listOf(hr(bin + 10 * MINUTE_MS, 90.0), steps(bin, 50.0)))

        val wide = assertNotNull(chartActivityBand(data, viewport)).stepsStrip.single()
        assertEquals(0.5f, wide.startFraction, EPS)
        assertEquals(0.5f + 5f / 360f, wide.endFraction, EPS)

        val zoomed = ChartViewport(bin - 5 * MINUTE_MS, bin + 15 * MINUTE_MS)
        val zoomedBin = assertNotNull(chartActivityBand(data, zoomed)).stepsStrip.single()
        assertEquals(0.25f, zoomedBin.startFraction, EPS)
        assertEquals(0.5f, zoomedBin.endFraction, EPS)

        val panned = ChartViewport(bin + 2 * MINUTE_MS, bin + 22 * MINUTE_MS)
        val edge = assertNotNull(chartActivityBand(data, panned)).stepsStrip.single()
        assertEquals(0f, edge.startFraction, EPS)
        assertEquals(0.15f, edge.endFraction, EPS)
    }

    @Test
    fun highestMeanIsTheVisibleMaximum() {
        val band = band(
            hr(start + HOUR_MS, 90.0),
            steps(start + HOUR_MS, 30.0),
            steps(start + 2 * HOUR_MS, 60.0),
            steps(start - HOUR_MS, 150.0),
        )

        assertEquals(60, band.highestStepsMean)
        assertEquals(2, band.stepsStrip.size)
    }

    private fun band(vararg samples: ChartActivitySample) =
        assertNotNull(chartActivityBand(ChartActivityData(samples = samples.toList()), viewport))

    private fun steps(utcMs: Long, value: Double) = ChartActivitySample(ActivityMetric.STEPS, utcMs, value)

    private fun hr(utcMs: Long, value: Double) = ChartActivitySample(ActivityMetric.HEART_RATE, utcMs, value)

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val MINUTE_MS = 60_000L
        const val EPS = 0.0001f
    }
}
