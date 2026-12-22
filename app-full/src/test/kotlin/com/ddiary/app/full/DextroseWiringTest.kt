package com.ddiary.app.full

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.TrendArrow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DextroseWiringTest {
    private fun reading(mgDl: Double, status: GlucosePlausibilityStatus) = GlucoseReading(
        id = "g",
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(1_000L, 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 1_000L,
    )

    @Test
    fun okReadingKeepsItsValueAndLoHasNone() {
        assertEquals(61.0, reading(61.0, GlucosePlausibilityStatus.OK).toDextroseReading()?.value?.mgDl)
        val lo = reading(40.0, GlucosePlausibilityStatus.LO).toDextroseReading()
        assertNull(lo?.value)
        assertEquals(1_000L, lo?.timeMs)
    }

    @Test
    fun implausibleOrMissingReadingNeverReachesTheRow() {
        assertNull(reading(10.0, GlucosePlausibilityStatus.IMPLAUSIBLE).toDextroseReading())
        assertNull((null as GlucoseReading?).toDextroseReading())
    }

    @Test
    fun onlyFallingArrowsCountAsFalling() {
        assertEquals(true, GlucoseTrend(-10.0, TrendArrow.FALLING_FAST).isFalling())
        assertEquals(true, GlucoseTrend(-6.0, TrendArrow.FALLING).isFalling())
        assertEquals(false, GlucoseTrend(0.0, TrendArrow.FLAT).isFalling())
        assertEquals(false, GlucoseTrend(8.0, TrendArrow.RISING).isFalling())
        assertEquals(false, (null as GlucoseTrend?).isFalling())
    }
}
