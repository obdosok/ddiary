package com.ddiary.ui.chart

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChartDoubleTapTest {
    private val first = ChartTapRecord(uptimeMs = 1_000L, position = Offset(100f, 80f))

    @Test
    fun aSecondTapWithinTheTimeoutAndNearTheFirstIsADoubleTap() {
        assertTrue(isChartDoubleTap(first, 1_200L, Offset(110f, 85f), TIMEOUT_MS, SLOP_PX))
    }

    @Test
    fun aSecondTapAfterTheTimeoutIsNot() {
        assertFalse(isChartDoubleTap(first, 1_000L + TIMEOUT_MS + 1, Offset(100f, 80f), TIMEOUT_MS, SLOP_PX))
    }

    @Test
    fun aSecondTapFarFromTheFirstIsNot() {
        assertFalse(isChartDoubleTap(first, 1_100L, Offset(100f + SLOP_PX + 1f, 80f), TIMEOUT_MS, SLOP_PX))
    }

    @Test
    fun withoutAPendingFirstTapThereIsNoDoubleTap() {
        assertFalse(isChartDoubleTap(null, 1_100L, Offset(100f, 80f), TIMEOUT_MS, SLOP_PX))
    }

    private companion object {
        const val TIMEOUT_MS = 300L
        const val SLOP_PX = 120f
    }
}
