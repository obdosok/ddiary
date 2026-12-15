package com.ddiary.ui.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
            )
        }
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
