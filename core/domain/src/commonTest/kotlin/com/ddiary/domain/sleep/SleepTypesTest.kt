package com.ddiary.domain.sleep

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepTypesTest {
    private val time = EventTime(utcEpochMs = 1_700_000_000_000L, utcOffsetSeconds = 3_600)
    private val start = time.utcEpochMs
    private val end = start + HOUR

    @Test
    fun stageCodesAreStableAndRoundTrip() {
        assertEquals(
            listOf("awake", "light", "deep", "rem", "sleeping", "out_of_bed", "unknown"),
            SleepStage.entries.map { it.code },
        )
        SleepStage.entries.forEach { assertEquals(it, SleepStage.fromCode(it.code)) }
    }

    @Test
    fun unknownStageCodesGiveNull() {
        assertNull(SleepStage.fromCode("nap"))
        assertNull(SleepStage.fromCode("REM"))
        assertNull(SleepStage.fromCode(""))
    }

    @Test
    fun spanEndMustBeAfterStart() {
        assertEquals(start + 1, span(start, start + 1).endUtcMs)
        assertFailsWith<IllegalArgumentException> { span(start, start) }
        assertFailsWith<IllegalArgumentException> { span(start, start - 1) }
    }

    @Test
    fun sessionEndMustBeAfterStart() {
        assertEquals(start + 1, session(start + 1).endUtcMs)
        assertFailsWith<IllegalArgumentException> { session(start) }
        assertFailsWith<IllegalArgumentException> { session(start - 1) }
    }

    @Test
    fun stagesMayTouchTheSessionEdgesAndEachOther() {
        val stages = listOf(span(start, start + 10), span(start + 10, end))
        assertEquals(stages, session(end, stages).stages)
        assertEquals(emptyList(), session(end).stages)
    }

    @Test
    fun stageStartingBeforeTheSessionIsRejected() {
        assertFailsWith<IllegalArgumentException> { session(end, listOf(span(start - 1, start + 10))) }
    }

    @Test
    fun stagePastTheSessionEndIsRejected() {
        assertFailsWith<IllegalArgumentException> { session(end, listOf(span(start, end + 1))) }
    }

    @Test
    fun overlappingStagesAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            session(end, listOf(span(start, start + 10), span(start + 9, start + 20)))
        }
    }

    @Test
    fun unorderedStagesAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            session(end, listOf(span(start + 10, start + 20), span(start, start + 10)))
        }
    }

    @Test
    fun eventsExposeProvenanceAndDeletionFlag() {
        val active = SleepSourceEvent.Session(
            source = SourceId.HEALTH_CONNECT,
            externalId = "z1",
            start = time,
            endUtcMs = end,
        )
        val deleted = SleepSourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "z1", eventTime = time)
        assertEquals(time, active.eventTime)
        assertEquals(emptyList(), active.stages)
        assertFalse(active.isDeleted)
        assertTrue(deleted.isDeleted)
        assertEquals("z1", deleted.externalId)
        assertEquals(time, deleted.eventTime)
    }

    private fun span(startMs: Long, endMs: Long) = SleepStageSpan(SleepStage.DEEP, startMs, endMs)

    private fun session(endUtcMs: Long, stages: List<SleepStageSpan> = emptyList()) = SleepSession(
        id = "z1",
        start = time,
        endUtcMs = endUtcMs,
        stages = stages,
        source = SourceId.HEALTH_CONNECT,
        externalId = "ext",
    )

    private companion object {
        const val HOUR = 3_600_000L
    }
}
