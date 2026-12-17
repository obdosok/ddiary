package com.ddiary.ui.screen.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeChartDisplayTest {
    @Test
    fun todayIsComputedFromTheClockWhenThePickerOpens() {
        val resources = RuntimeEnvironment.getApplication().resources
        val clock = FakeClock(utc(2026, 12, 15, 23, 55))
        val display = createChartDisplay(
            resources = resources,
            locale = Locale.ENGLISH,
            displayUnit = DisplayUnit.MG_DL,
            clock = clock,
            offsetSecondsAt = { 0 },
        )

        assertEquals(LocalDate.of(2026, 12, 15), display.today())

        clock.epochMs = utc(2026, 12, 16, 0, 5)

        assertEquals(LocalDate.of(2026, 12, 16), display.today())
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
}
