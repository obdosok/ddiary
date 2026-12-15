package com.ddiary.ui.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals

class ChartPointTest {
    @Test
    fun mapsAReadingWithItsTimeOffsetValueStatusAndSourceStrand() {
        val reading = GlucoseReading(
            id = "r1",
            value = GlucoseValue.fromMgDl(126.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(utcEpochMs = 1_767_000_000_000L, utcOffsetSeconds = 7_200),
            source = SourceId("libre_ble"),
            externalId = null,
            updatedAtMs = 1_000,
        )

        val point = ChartPoint.from(reading)

        assertEquals(1_767_000_000_000L, point.utcMs)
        assertEquals(7_200, point.offsetSeconds)
        assertEquals(GlucoseValue.fromMgDl(126.0), point.value)
        assertEquals(GlucosePlausibilityStatus.OK, point.status)
        assertEquals("libre_ble", point.strand)
    }
}
