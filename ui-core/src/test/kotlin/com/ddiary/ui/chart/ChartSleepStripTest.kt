package com.ddiary.ui.chart

import com.ddiary.domain.sleep.SleepStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartSleepStripTest {
    private val start = 36 * HOUR_MS
    private val viewport = ChartViewport(start, start + 6 * HOUR_MS)

    @Test
    fun noSleepInTheLoadedRangeMeansNoStrip() {
        assertNull(chartSleepStrip(ChartSleepData(), viewport))
    }

    @Test
    fun sleepOutsideTheViewportKeepsTheStripWithoutBars() {
        val data = ChartSleepData(listOf(sleepSession("n", start - 10 * HOUR_MS, start - 2 * HOUR_MS)))

        assertTrue(assertNotNull(chartSleepStrip(data, viewport)).bars.isEmpty())
    }

    @Test
    fun aBarSpansItsSessionAsFractionsOfTheViewport() {
        val data = ChartSleepData(listOf(sleepSession("n", start + HOUR_MS, start + 4 * HOUR_MS)))

        val bar = assertNotNull(chartSleepStrip(data, viewport)).bars.single()

        assertEquals(1f / 6f, bar.startFraction, EPSILON)
        assertEquals(4f / 6f, bar.endFraction, EPSILON)
    }

    @Test
    fun aBarRunningOutOfTheViewportIsClippedToItsEdges() {
        val data = ChartSleepData(listOf(sleepSession("n", start - 2 * HOUR_MS, start + 9 * HOUR_MS)))

        val bar = assertNotNull(chartSleepStrip(data, viewport)).bars.single()

        assertEquals(0f, bar.startFraction, EPSILON)
        assertEquals(1f, bar.endFraction, EPSILON)
    }

    @Test
    fun zoomingInStretchesTheBarAndPanningMovesIt() {
        val data = ChartSleepData(listOf(sleepSession("n", start + 2 * HOUR_MS, start + 3 * HOUR_MS)))
        val zoomed = ChartViewport(start + HOUR_MS, start + 4 * HOUR_MS)
        val panned = ChartViewport(start + HOUR_MS, start + 7 * HOUR_MS)

        val inZoom = assertNotNull(chartSleepStrip(data, zoomed)).bars.single()
        val inPan = assertNotNull(chartSleepStrip(data, panned)).bars.single()

        assertEquals(1f / 3f, inZoom.startFraction, EPSILON)
        assertEquals(2f / 3f, inZoom.endFraction, EPSILON)
        assertEquals(1f / 6f, inPan.startFraction, EPSILON)
        assertEquals(2f / 6f, inPan.endFraction, EPSILON)
    }

    @Test
    fun stagesGoToFourRowsAwakeRemLightDeepFromTopToBottom() {
        assertEquals(
            listOf(ChartSleepLevel.AWAKE, ChartSleepLevel.REM, ChartSleepLevel.LIGHT, ChartSleepLevel.DEEP),
            ChartSleepLevel.entries,
        )
        assertEquals(ChartSleepLevel.AWAKE, chartSleepLevel(SleepStage.AWAKE))
        assertEquals(ChartSleepLevel.REM, chartSleepLevel(SleepStage.REM))
        assertEquals(ChartSleepLevel.LIGHT, chartSleepLevel(SleepStage.LIGHT))
        assertEquals(ChartSleepLevel.DEEP, chartSleepLevel(SleepStage.DEEP))
    }

    @Test
    fun genericSleepingIsDrawnOnTheLightRowAndOutOfBedOnTheAwakeRow() {
        assertEquals(ChartSleepLevel.LIGHT, chartSleepLevel(SleepStage.SLEEPING))
        assertEquals(ChartSleepLevel.AWAKE, chartSleepLevel(SleepStage.OUT_OF_BED))
    }

    @Test
    fun anUnknownStageHasNoRowAndIsNotDrawn() {
        assertNull(chartSleepLevel(SleepStage.UNKNOWN))
        val session = sleepSession(
            "n", start, start + 2 * HOUR_MS,
            listOf(
                stageSpan(SleepStage.UNKNOWN, start, start + HOUR_MS),
                stageSpan(SleepStage.DEEP, start + HOUR_MS, start + 2 * HOUR_MS),
            ),
        )

        val bar = assertNotNull(chartSleepStrip(ChartSleepData(listOf(session)), viewport)).bars.single()

        assertEquals(listOf(ChartSleepLevel.DEEP), bar.segments.map { it.level })
    }

    @Test
    fun segmentsFollowTheStagesAndAreClippedToTheViewport() {
        val session = sleepSession(
            "n", start - HOUR_MS, start + 3 * HOUR_MS,
            listOf(
                stageSpan(SleepStage.LIGHT, start - HOUR_MS, start + HOUR_MS),
                stageSpan(SleepStage.REM, start + HOUR_MS, start + 3 * HOUR_MS),
            ),
        )

        val bar = assertNotNull(chartSleepStrip(ChartSleepData(listOf(session)), viewport)).bars.single()

        assertEquals(listOf(ChartSleepLevel.LIGHT, ChartSleepLevel.REM), bar.segments.map { it.level })
        assertEquals(0f, bar.segments[0].startFraction, EPSILON)
        assertEquals(1f / 6f, bar.segments[0].endFraction, EPSILON)
        assertEquals(1f / 6f, bar.segments[1].startFraction, EPSILON)
        assertEquals(3f / 6f, bar.segments[1].endFraction, EPSILON)
    }

    @Test
    fun aSessionWithoutStagesIsOneFlatBar() {
        val data = ChartSleepData(listOf(sleepSession("n", start + HOUR_MS, start + 3 * HOUR_MS)))

        val strip = assertNotNull(chartSleepStrip(data, viewport))

        assertTrue(strip.bars.single().isFlat)
        assertTrue(strip.bars.single().segments.isEmpty())
        assertTrue(!strip.hasStages)
    }

    @Test
    fun aSessionWithStagesIsNotFlat() {
        val stages = listOf(stageSpan(SleepStage.DEEP, start, start + HOUR_MS))
        val session = sleepSession("n", start, start + HOUR_MS, stages)

        val strip = assertNotNull(chartSleepStrip(ChartSleepData(listOf(session)), viewport))

        assertTrue(!strip.bars.single().isFlat)
        assertTrue(strip.hasStages)
    }

    @Test
    fun minutesPerStageFollowTheRowOrderAndMergeGenericStages() {
        val session = sleepSession(
            "n", start, start + 4 * HOUR_MS,
            listOf(
                stageSpan(SleepStage.DEEP, start, start + HOUR_MS),
                stageSpan(SleepStage.SLEEPING, start + HOUR_MS, start + 2 * HOUR_MS),
                stageSpan(SleepStage.LIGHT, start + 2 * HOUR_MS, start + 3 * HOUR_MS),
                stageSpan(SleepStage.AWAKE, start + 3 * HOUR_MS, start + 3 * HOUR_MS + 5 * MINUTE_MS),
            ),
        )

        assertEquals(
            listOf(ChartSleepLevel.AWAKE to 5L, ChartSleepLevel.LIGHT to 120L, ChartSleepLevel.DEEP to 60L),
            session.stageMinutes(),
        )
    }

    @Test
    fun aSessionWithoutStagesHasNoStageMinutes() {
        assertTrue(sleepSession("n", start, start + HOUR_MS).stageMinutes().isEmpty())
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val EPSILON = 0.0001f
    }
}
