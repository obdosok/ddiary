package com.ddiary.domain.activity

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActivityTypesTest {
    private val time = EventTime(utcEpochMs = 1_700_000_040_000L, utcOffsetSeconds = 3_600)

    @Test
    fun storageCodesAreStableAndRoundTrip() {
        assertEquals(listOf("heart_rate", "steps"), ActivityMetric.entries.map { it.code })
        assertEquals(
            listOf("walking", "running", "cycling", "swimming", "strength", "interval", "other"),
            ActivityType.entries.map { it.code },
        )
        assertEquals(listOf("light", "moderate", "vigorous"), ActivityIntensity.entries.map { it.code })
        ActivityMetric.entries.forEach { assertEquals(it, ActivityMetric.fromCode(it.code)) }
        ActivityType.entries.forEach { assertEquals(it, ActivityType.fromCode(it.code)) }
        ActivityIntensity.entries.forEach { assertEquals(it, ActivityIntensity.fromCode(it.code)) }
    }

    @Test
    fun unknownCodesGiveNull() {
        assertNull(ActivityMetric.fromCode("pulse"))
        assertNull(ActivityType.fromCode("yoga"))
        assertNull(ActivityType.fromCode("RUNNING"))
        assertNull(ActivityIntensity.fromCode(""))
    }

    @Test
    fun sampleAcceptsZeroAndRejectsNegativeAndNonFiniteValues() {
        assertEquals(0.0, sample(0.0).value)
        assertFailsWith<IllegalArgumentException> { sample(-0.1) }
        assertFailsWith<IllegalArgumentException> { sample(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { sample(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun sessionEndMustBeAfterStart() {
        assertEquals(time.utcEpochMs + 1, session(time.utcEpochMs + 1).endUtcMs)
        assertFailsWith<IllegalArgumentException> { session(time.utcEpochMs) }
        assertFailsWith<IllegalArgumentException> { session(time.utcEpochMs - 1) }
    }

    @Test
    fun sampleRequiresMinuteAlignedStart() {
        assertFailsWith<IllegalArgumentException> {
            ActivitySample(
                ActivityMetric.STEPS,
                EventTime(time.utcEpochMs + 1, 3_600),
                1.0,
                SourceId.HEALTH_CONNECT,
            )
        }
    }

    @Test
    fun sampleEventDerivesExternalIdFromMetricAndMinute() {
        val event = ActivitySourceEvent.Sample(
            source = SourceId.HEALTH_CONNECT,
            metric = ActivityMetric.STEPS,
            minuteStart = time,
            value = 42.0,
        )
        assertEquals("steps:1700000040000", event.externalId)
        assertEquals(time, event.eventTime)
        assertFalse(event.isDeleted)
    }

    @Test
    fun sessionEventsExposeProvenanceAndDeletionFlag() {
        val active = ActivitySourceEvent.Session(
            source = SourceId.HEALTH_CONNECT,
            externalId = "s1",
            start = time,
            endUtcMs = time.utcEpochMs + 60_000,
            type = ActivityType.RUNNING,
        )
        val deleted = ActivitySourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "s1", eventTime = time)
        assertEquals(time, active.eventTime)
        assertFalse(active.isDeleted)
        assertTrue(deleted.isDeleted)
        assertEquals("s1", deleted.externalId)
    }

    private fun sample(value: Double) = ActivitySample(
        metric = ActivityMetric.HEART_RATE,
        minuteStart = time,
        value = value,
        source = SourceId.HEALTH_CONNECT,
    )

    private fun session(endUtcMs: Long) = ActivitySession(
        id = "a1",
        start = time,
        endUtcMs = endUtcMs,
        type = ActivityType.WALKING,
        intensity = null,
        note = null,
        source = SourceId.MANUAL,
        externalId = null,
    )
}
