package com.ddiary.domain.insulin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AirShotWindowTest {
    @Test
    fun acceptsOneTwoThreeAndFiveMinutes() {
        listOf(1, 2, 3, 5).forEach { minutes ->
            assertEquals(minutes, AirShotWindow(minutes).minutes)
            assertEquals(AirShotWindow(minutes), AirShotWindow.fromMinutes(minutes))
        }
    }

    @Test
    fun defaultsToTwoMinutes() {
        assertEquals(2, AirShotWindow.DEFAULT.minutes)
    }

    @Test
    fun rejectsAnyOtherValue() {
        listOf(0, 4, 6, -1, 10).forEach { minutes ->
            assertFailsWith<IllegalArgumentException> { AirShotWindow(minutes) }
            assertNull(AirShotWindow.fromMinutes(minutes))
        }
    }
}
