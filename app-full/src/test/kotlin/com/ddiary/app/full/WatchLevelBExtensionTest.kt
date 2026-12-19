package com.ddiary.app.full

import com.ddiary.platform.watch.WatchLine
import com.ddiary.platform.watch.WatchPoint
import com.ddiary.ui.full.home.WatchFields
import com.ddiary.ui.full.home.WatchGraphLine
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchLevelBExtensionTest {
    @Test
    fun theFieldsAndTheLinesReachTheExtensionUnchanged() {
        val fields = WatchFields(
            "+2.0", "FortyFiveUp", isHigh = true, isLow = false, tir = "60", tirLow = "10", tirHigh = "30",
        )
        val lines = listOf(WatchGraphLine("high", "0xFFFF00", listOf(5L to 200.0)))

        val extension = toWatchExtension(fields, lines)

        assertEquals("+2.0", extension.delta)
        assertEquals("FortyFiveUp", extension.trend)
        assertEquals(true, extension.isHigh)
        assertEquals(false, extension.isLow)
        assertEquals(listOf("60", "10", "30"), listOf(extension.tir, extension.tirLow, extension.tirHigh))
        assertEquals(listOf(WatchLine("high", "0xFFFF00", listOf(WatchPoint(5L, 200.0)))), extension.graphLines)
    }
}
