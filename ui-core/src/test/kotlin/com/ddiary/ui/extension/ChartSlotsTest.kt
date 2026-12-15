package com.ddiary.ui.extension

import androidx.compose.ui.graphics.Color
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.chart.ChartPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartSlotsTest {
    @Test
    fun defaultLineStyleUsesOneNeutralColourForEveryPoint() {
        val slots = ChartSlots()
        val first = point(100.0)
        val second = point(250.0).copy(status = GlucosePlausibilityStatus.OUT_OF_RANGE)

        assertEquals(ChartLineStyle(Color(0xFF2B3036)), slots.lineStyle(first))
        assertEquals(slots.lineStyle(first), slots.lineStyle(second))
    }

    @Test
    fun defaultLevelAEmptySlotsAreNull() {
        val slots = ChartSlots()

        assertNull(slots.background)
        assertNull(slots.headerTrailing)
        assertNull(slots.extraTiles)
    }

    private fun point(mgDl: Double): ChartPoint = ChartPoint(
        utcMs = 1_000L,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        strand = "libre_ble",
    )
}
