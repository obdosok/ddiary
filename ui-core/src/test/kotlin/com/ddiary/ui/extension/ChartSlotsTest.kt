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
    fun defaultLevelAEmptySlotsAreNull() {
        val slots = ChartSlots()

        assertNull(slots.lineStyle)
        assertNull(slots.background)
        assertNull(slots.headerTrailing)
        assertNull(slots.headerMeta)
        assertNull(slots.extraTiles)
        assertNull(slots.tiles.insulinLine)
        assertNull(slots.tiles.insulinOnClick)
        assertNull(slots.tiles.insulinOverlay)
        assertNull(slots.tiles.foodLine)
    }

    @Test
    fun aProvidedLineStyleAppliesToEachPoint() {
        val slots = ChartSlots(lineStyle = { ChartLineStyle(Color.Red) })

        assertEquals(ChartLineStyle(Color.Red), slots.lineStyle?.invoke(point(100.0)))
    }

    private fun point(mgDl: Double): ChartPoint = ChartPoint(
        utcMs = 1_000L,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        strand = "libre_ble",
    )
}
