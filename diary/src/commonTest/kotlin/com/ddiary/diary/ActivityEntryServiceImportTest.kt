package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent
import com.ddiary.domain.activity.ActivityType
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ActivityEntryServiceImportTest {
    private val now = 1_700_000_000_000L
    private val base = now - now % MIN
    private val clock = FakeClock(epochMs = now)
    private val logger = FakeLogger()
    private val repository = FakeActivityRepository()
    private val service = ActivityEntryService(repository, clock, SequentialIdGenerator(), logger)
    private val traceId = TraceId("trace-import")

    @Test
    fun writesSamplesAndSessionsInOneTransaction() = runTest {
        val result = service.importBatch(
            listOf(
                heartRate(70.0, base - MIN),
                steps(12.0, base - 2 * MIN),
                session("s1", now - 3_600_000, now - 1_800_000),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 3, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertEquals(1, repository.importBatches.size)
        val samples = repository.observeSamples(0, Long.MAX_VALUE).first()
        assertEquals(listOf(ActivityMetric.STEPS, ActivityMetric.HEART_RATE), samples.map { it.metric })
        assertEquals("hc-channel", samples.first().sourceChannel)
        val stored = repository.observeSessions(0, Long.MAX_VALUE).first().single()
        assertEquals("s1", stored.externalId)
        assertEquals(SourceId.HEALTH_CONNECT, stored.source)
        assertEquals(ActivityType.RUNNING, stored.type)
    }

    @Test
    fun heartRateBoundsAre20To250Inclusive() = runTest {
        val result = service.importBatch(
            listOf(
                heartRate(20.0, base - MIN),
                heartRate(250.0, base - 2 * MIN),
                heartRate(19.9, base - 3 * MIN),
                heartRate(250.1, base - 4 * MIN),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 2, ignored = 0, skippedInvalid = 2, skippedFuture = 0), result)
        assertEquals(
            listOf(250.0, 20.0),
            repository.observeSamples(0, Long.MAX_VALUE).first().map { it.value },
        )
    }

    @Test
    fun invalidStepsValuesAreSkippedButZeroIsKept() = runTest {
        val result = service.importBatch(
            listOf(
                steps(0.0, base - MIN),
                steps(-1.0, base - 2 * MIN),
                steps(Double.NaN, base - 3 * MIN),
                steps(Double.POSITIVE_INFINITY, base - 4 * MIN),
                steps(300.0, base - 5 * MIN),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 2, ignored = 0, skippedInvalid = 3, skippedFuture = 0), result)
    }

    @Test
    fun futureSampleBoundIs60Seconds() = runTest {
        clock.epochMs = base
        val result = service.importBatch(
            listOf(heartRate(70.0, base + MIN), heartRate(71.0, base + 2 * MIN)),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 1), result)
        assertEquals(listOf(70.0), repository.observeSamples(0, Long.MAX_VALUE).first().map { it.value })
    }

    @Test
    fun sessionNotEndingAfterStartIsSkipped() = runTest {
        val result = service.importBatch(
            listOf(
                session("equal", now - 2_000, now - 2_000),
                session("before", now - 2_000, now - 3_000),
                session("ok", now - 2_000, now - 1_999),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 2, skippedFuture = 0), result)
        assertEquals(listOf("ok"), repository.observeSessions(0, Long.MAX_VALUE).first().map { it.externalId })
    }

    @Test
    fun reimportReplacesMinuteAndSessionAndDeletionHidesIt() = runTest {
        service.importBatch(
            listOf(heartRate(70.0, base - MIN), session("s1", now - 5_000, now - 1_000)),
            traceId,
        )
        service.importBatch(
            listOf(heartRate(90.0, base - MIN), session("s1", now - 5_000, now - 500)),
            traceId,
        )

        assertEquals(listOf(90.0), repository.observeSamples(0, Long.MAX_VALUE).first().map { it.value })
        assertEquals(listOf(now - 500), repository.observeSessions(0, Long.MAX_VALUE).first().map { it.endUtcMs })

        val deletion = ActivitySourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "s1", eventTime = time(now))
        val result = service.importBatch(listOf(deletion), traceId)

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertTrue(repository.observeSessions(0, Long.MAX_VALUE).first().isEmpty())
        val write = repository.importBatches.last().single() as ActivityImportWrite.SessionDeleted
        assertEquals(now, write.deletedAtMs)
        assertEquals(now, write.updatedAtMs)
    }

    @Test
    fun deletionOfUnknownSessionIsIgnored() = runTest {
        val deletion = ActivitySourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "ghost", eventTime = time(now))

        val result = service.importBatch(listOf(deletion), traceId)

        assertEquals(ActivityImportResult(written = 0, ignored = 1, skippedInvalid = 0, skippedFuture = 0), result)
    }

    @Test
    fun userDeletedImportedSessionIsNotRestoredByReimport() = runTest {
        service.importBatch(listOf(session("s1", now - 5_000, now - 1_000)), traceId)
        val id = repository.observeSessions(0, Long.MAX_VALUE).first().single().id
        service.delete(id, traceId)

        val result = service.importBatch(listOf(session("s1", now - 5_000, now - 1_000)), traceId)

        assertEquals(ActivityImportResult(written = 0, ignored = 1, skippedInvalid = 0, skippedFuture = 0), result)
        assertTrue(repository.observeSessions(0, Long.MAX_VALUE).first().isEmpty())
    }

    @Test
    fun allSkippedBatchTouchesNoStorage() = runTest {
        repository.failure = IllegalStateException("must not be called")

        val result = service.importBatch(listOf(heartRate(5.0, base - MIN)), traceId)

        assertEquals(ActivityImportResult(written = 0, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertTrue(repository.importBatches.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storageFailureIsLoggedOnceWithoutValues() = runTest {
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> { service.importBatch(listOf(heartRate(133.0, base - MIN)), traceId) }

        val record = logger.records.single()
        assertEquals("diary.activity_write_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertTrue(!record.toString().contains("133"))
    }

    @Test
    fun cancellationIsRethrownUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            service.importBatch(listOf(heartRate(70.0, base - MIN)), traceId)
        }
        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.observeSamples(0, Long.MAX_VALUE).first().isEmpty())
    }


    @Test
    fun sampleMinuteMustBeAlignedAndPositive() = runTest {
        val result = service.importBatch(
            listOf(
                heartRate(70.0, base - MIN),
                heartRate(70.0, base - MIN + 1),
                heartRate(70.0, base - MIN - 1),
                heartRate(70.0, 0),
                heartRate(70.0, -MIN),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 4, skippedFuture = 0), result)
    }

    @Test
    fun stepsPerMinuteBoundIs300() = runTest {
        val result = service.importBatch(
            listOf(steps(300.0, base - MIN), steps(300.5, base - 2 * MIN)),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertEquals(listOf(300.0), repository.observeSamples(0, Long.MAX_VALUE).first().map { it.value })
    }

    @Test
    fun sessionStartOrEndMoreThan60SecondsAheadIsFuture() = runTest {
        val result = service.importBatch(
            listOf(
                session("end-ok", now - 1_000, now + 60_000),
                session("end-late", now - 1_000, now + 60_001),
                session("start-ok", now + 60_000 - 10, now + 60_000),
                session("start-late", now + 60_001, now + 70_000),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 2, ignored = 0, skippedInvalid = 0, skippedFuture = 2), result)
        assertEquals(
            setOf("end-ok", "start-ok"),
            repository.observeSessions(0, Long.MAX_VALUE).first().map { it.externalId }.toSet(),
        )
    }

    @Test
    fun sessionLongerThan24HoursIsInvalid() = runTest {
        val day = 24 * 60 * MIN
        val result = service.importBatch(
            listOf(
                session("exact", now - day - 1_000, now - 1_000),
                session("over", now - day - 1_001, now - 1_000),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertEquals(listOf("exact"), repository.observeSessions(0, Long.MAX_VALUE).first().map { it.externalId })
    }

    @Test
    fun importedNoteIsTrimmedBlankToNullAndCutTo200() = runTest {
        service.importBatch(
            listOf(
                session("blank", now - 4_000, now - 3_000, note = "   "),
                session("trim", now - 3_000, now - 2_000, note = "  run  "),
                session("n200", now - 2_000, now - 1_500, note = "n".repeat(200)),
                session("n201", now - 1_500, now - 1_000, note = "n".repeat(201)),
            ),
            traceId,
        )

        val notes = repository.observeSessions(0, Long.MAX_VALUE).first().associate { it.externalId to it.note }
        assertEquals(null, notes["blank"])
        assertEquals("run", notes["trim"])
        assertEquals(200, notes["n200"]?.length)
        assertEquals(200, notes["n201"]?.length)
    }

    @Test
    fun sourceDeletedSessionComesBackWhenSourceSendsItAgain() = runTest {
        service.importBatch(listOf(session("s1", now - 5_000, now - 1_000)), traceId)
        service.importBatch(
            listOf(ActivitySourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "s1", eventTime = time(now))),
            traceId,
        )
        assertTrue(repository.observeSessions(0, Long.MAX_VALUE).first().isEmpty())

        val result = service.importBatch(listOf(session("s1", now - 5_000, now - 1_000)), traceId)

        assertEquals(ActivityImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertEquals(listOf("s1"), repository.observeSessions(0, Long.MAX_VALUE).first().map { it.externalId })
    }

    @Test
    fun mixedBatchIsOneImportCallWithAllWritesInEventOrder() = runTest {
        service.importBatch(listOf(session("old", now - 9_000, now - 8_000)), traceId)
        repository.importBatches.clear()

        service.importBatch(
            listOf(
                heartRate(70.0, base - MIN),
                session("s1", now - 5_000, now - 1_000),
                steps(12.0, base - 2 * MIN),
                ActivitySourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, "old", eventTime = time(now)),
            ),
            traceId,
        )

        val batch = repository.importBatches.single()
        assertEquals(
            listOf("Sample", "Session", "Sample", "SessionDeleted"),
            batch.map { it::class.simpleName },
        )
    }

    private fun time(utcMs: Long) = EventTime(utcMs, 3_600)

    private fun heartRate(value: Double, minuteMs: Long) = ActivitySourceEvent.Sample(
        source = SourceId.HEALTH_CONNECT,
        metric = ActivityMetric.HEART_RATE,
        minuteStart = time(minuteMs),
        value = value,
    )

    private fun steps(value: Double, minuteMs: Long) = ActivitySourceEvent.Sample(
        source = SourceId.HEALTH_CONNECT,
        metric = ActivityMetric.STEPS,
        minuteStart = time(minuteMs),
        value = value,
        sourceChannel = "hc-channel",
    )

    private fun session(
        externalId: String,
        startMs: Long,
        endMs: Long,
        note: String? = null,
    ) = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = time(startMs),
        endUtcMs = endMs,
        type = ActivityType.RUNNING,
        note = note,
    )

    private companion object {
        const val MIN = 60_000L
    }
}
