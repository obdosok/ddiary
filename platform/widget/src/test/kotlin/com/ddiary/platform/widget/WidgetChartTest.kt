package com.ddiary.platform.widget

import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetChartTest {
    private fun chart(vararg r: com.ddiary.diary.GlucoseReading, band: Pair<Double, Double>? = null) =
        buildWidgetChart(r.toList(), NOW, widthPx = 240f, heightPx = 100f, rangeBandMgDl = band)

    @Test
    fun windowBoundsMapToLeftAndRightEdges() {
        val result = chart(reading(240), reading(0))

        val points = result.strands.flatten()
        assertEquals(0f, points.first().x)
        assertEquals(240f, points.last().x)
    }

    @Test
    fun readingsOlderThanFourHoursOrInTheFutureAreDropped() {
        val result = chart(reading(241), reading(120), reading(-1))

        assertEquals(1, result.strands.single().size)
    }

    @Test
    fun gapOverFifteenMinutesBreaksTheLine() {
        val result = chart(reading(60), reading(45), reading(25), reading(10))

        assertEquals(listOf(2, 2), result.strands.map { it.size })
    }

    @Test
    fun gapOfExactlyFifteenMinutesKeepsTheLine() {
        val result = chart(reading(30), reading(15), reading(0))

        assertEquals(1, result.strands.size)
    }

    @Test
    fun implausibleReadingsAreHidden() {
        val result = chart(reading(20), reading(10, status = GlucosePlausibilityStatus.IMPLAUSIBLE), reading(5))

        assertEquals(2, result.strands.single().size)
        assertTrue(result.edgeMarkers.isEmpty())
        assertTrue(result.manualDots.isEmpty())
    }

    @Test
    fun loAndHiAreEdgeMarkersAndNotLinePoints() {
        val result = chart(
            reading(20, mgDl = 40.0, status = GlucosePlausibilityStatus.LO),
            reading(10, mgDl = 500.0, status = GlucosePlausibilityStatus.HI),
        )

        assertTrue(result.strands.isEmpty())
        assertEquals(listOf(true, false), result.edgeMarkers.map { it.isLow })
    }

    @Test
    fun valuesAreClampedToTheChartRange() {
        val result = chart(reading(10, mgDl = 20.0), reading(5, mgDl = 900.0))

        val (low, high) = result.strands.single()
        assertEquals(100f, low.y)
        assertEquals(0f, high.y)
    }

    @Test
    fun manualReadingsAreDotsOffTheLine() {
        val result = chart(reading(10), reading(5, source = SourceId.MANUAL))

        assertEquals(1, result.strands.single().size)
        assertEquals(1, result.manualDots.size)
    }

    @Test
    fun rangeBandIsMappedOnlyWhenGiven() {
        assertNull(chart(reading(5)).rangeBand)
        val band = assertNotNull(chart(reading(5), band = 70.0 to 180.0).rangeBand)
        assertTrue(band.first < band.second)
    }
}
