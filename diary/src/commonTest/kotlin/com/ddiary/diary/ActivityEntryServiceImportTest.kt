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
    private val clock = FakeClock(epochMs = now)
    private val logger = FakeLogger()
    private val repository = FakeActivityRepository()
    private val service = ActivityEntryService(repository, clock, SequentialIdGenerator(), logger)
    private val traceId = TraceId("trace-import")

    @Test
    fun writesSamplesAndSessionsInOneTransaction() = runTest {
        val result = service.importBatch(
            listOf(
                heartRate(70.0, now - 60_000),
                steps(12.0, now - 120_000),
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
                heartRate(20.0, now - 1_000),
                heartRate(250.0, now - 2_000),
                heartRate(19.9, now - 3_000),
                heartRate(250.1, now - 4_000),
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
                steps(0.0, now - 1_000),
                steps(-1.0, now - 2_000),
                steps(Double.NaN, now - 3_000),
                steps(Double.POSITIVE_INFINITY, now - 4_000),
                steps(500.0, now - 5_000),
            ),
            traceId,
        )

        assertEquals(ActivityImportResult(written = 2, ignored = 0, skippedInvalid = 3, skippedFuture = 0), result)
    }

    @Test
    fun futureSampleBoundIs60Seconds() = runTest {
        val result = service.importBatch(
            listOf(heartRate(70.0, now + 60_000), heartRate(71.0, now + 60_001)),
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
        service.importBatch(listOf(heartRate(70.0, now - 60_000), session("s1", now - 5_000, now - 1_000)), traceId)
        service.importBatch(listOf(heartRate(90.0, now - 60_000), session("s1", now - 5_000, now - 500)), traceId)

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

        val result = service.importBatch(listOf(heartRate(5.0, now - 1_000)), traceId)

        assertEquals(ActivityImportResult(written = 0, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertTrue(repository.importBatches.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storageFailureIsLoggedOnceWithoutValues() = runTest {
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> { service.importBatch(listOf(heartRate(133.0, now - 1_000)), traceId) }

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
            service.importBatch(listOf(heartRate(70.0, now - 1_000)), traceId)
        }
        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.observeSamples(0, Long.MAX_VALUE).first().isEmpty())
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

    private fun session(externalId: String, startMs: Long, endMs: Long) = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = time(startMs),
        endUtcMs = endMs,
        type = ActivityType.RUNNING,
    )
}
