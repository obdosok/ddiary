package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
import com.ddiary.domain.sleep.SleepSourceEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SleepEntryServiceTest {
    private val now = 1_700_000_000_000L
    private val clock = FakeClock(epochMs = now)
    private val logger = FakeLogger()
    private val repository = FakeSleepRepository()
    private val service = SleepEntryService(repository, clock, SequentialIdGenerator(), logger)
    private val traceId = TraceId("trace-sleep")

    @Test
    fun writesSessionWithStagesInOneTransaction() = runTest {
        val stages = listOf(
            span(SleepStage.LIGHT, now - 7_000, now - 5_000),
            span(SleepStage.REM, now - 5_000, now - 2_000),
        )
        val result = service.importBatch(listOf(session("z1", now - 8_000, now - 1_000, stages)), traceId)

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertEquals(1, repository.importBatches.size)
        val stored = sessions().first().single()
        assertEquals("z1", stored.externalId)
        assertEquals(SourceId.HEALTH_CONNECT, stored.source)
        assertEquals(stages, stored.stages)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun sessionNotEndingAfterStartIsSkippedAndLoggedOnce() = runTest {
        val result = service.importBatch(
            listOf(
                session("equal", now - 2_000, now - 2_000),
                session("before", now - 2_000, now - 3_000),
                session("ok", now - 2_000, now - 1_999),
            ),
            traceId,
        )

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 2, skippedFuture = 0), result)
        assertEquals(listOf("ok"), sessions().first().map { it.externalId })
        assertEquals(2, logger.records.size)
    }

    @Test
    fun sessionLongerThan24HoursIsInvalidAndExactly24HoursIsKept() = runTest {
        val result = service.importBatch(
            listOf(
                session("exact", now - DAY - 1_000, now - 1_000),
                session("over", now - DAY - 1_001, now - 1_000),
            ),
            traceId,
        )

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertEquals(listOf("exact"), sessions().first().map { it.externalId })
    }

    @Test
    fun sessionStartOrEndMoreThan60SecondsAheadIsFuture() = runTest {
        val result = service.importBatch(
            listOf(
                session("end-ok", now - 1_000, now + 60_000),
                session("end-late", now - 1_000, now + 61_000),
                session("end-late-1ms", now - 1_000, now + 60_001),
                session("start-ok", now + 60_000 - 10, now + 60_000),
                session("start-late", now + 60_001, now + 70_000),
            ),
            traceId,
        )

        assertEquals(SleepImportResult(written = 2, ignored = 0, skippedInvalid = 0, skippedFuture = 3), result)
        assertEquals(setOf("end-ok", "start-ok"), sessions().first().map { it.externalId }.toSet())
        assertEquals(3, logger.records.size)
    }

    @Test
    fun invalidStagesSkipTheSession() = runTest {
        val start = now - 10_000
        val end = now - 1_000
        val result = service.importBatch(
            listOf(
                session("before", start, end, listOf(span(SleepStage.DEEP, start - 1, start + 100))),
                session("past-end", start, end, listOf(span(SleepStage.DEEP, start, end + 1))),
                session(
                    "overlap",
                    start,
                    end,
                    listOf(span(SleepStage.DEEP, start, start + 100), span(SleepStage.REM, start + 99, start + 200)),
                ),
                session(
                    "unordered",
                    start,
                    end,
                    listOf(span(SleepStage.DEEP, start + 100, start + 200), span(SleepStage.REM, start, start + 100)),
                ),
                session(
                    "edges",
                    start,
                    end,
                    listOf(span(SleepStage.DEEP, start, start + 100), span(SleepStage.REM, start + 100, end)),
                ),
            ),
            traceId,
        )

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 4, skippedFuture = 0), result)
        assertEquals(listOf("edges"), sessions().first().map { it.externalId })
    }

    @Test
    fun rejectedEventIsLoggedOnceWithTraceIdAndNoHealthData() = runTest {
        val stages = listOf(span(SleepStage.DEEP, now - 5_000, now - 4_000))
        service.importBatch(listOf(session("secret-id", now - 2_000, now - 3_000, stages)), traceId)

        val record = logger.records.single()
        assertEquals("diary.sleep_write_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.WARN, record.severity)
        assertEquals(null, record.error)
        assertTrue(!record.toString().contains("secret-id"))
        assertTrue(!record.toString().contains((now - 2_000).toString()))
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun reimportReplacesSessionAndStagesAndDeletionHidesIt() = runTest {
        service.importBatch(
            listOf(session("z1", now - 5_000, now - 1_000, listOf(span(SleepStage.LIGHT, now - 5_000, now - 4_000)))),
            traceId,
        )
        service.importBatch(
            listOf(session("z1", now - 5_000, now - 500, listOf(span(SleepStage.DEEP, now - 3_000, now - 2_000)))),
            traceId,
        )

        val stored = sessions().first().single()
        assertEquals(now - 500, stored.endUtcMs)
        assertEquals(listOf(SleepStage.DEEP), stored.stages.map { it.stage })

        val result = service.importBatch(listOf(deletion("z1")), traceId)

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertTrue(sessions().first().isEmpty())
        val write = repository.importBatches.last().single() as SleepImportWrite.SessionDeleted
        assertEquals(now, write.deletedAtMs)
        assertEquals(now, write.updatedAtMs)
    }

    @Test
    fun deletionOfUnknownSessionIsIgnored() = runTest {
        val result = service.importBatch(listOf(deletion("ghost")), traceId)

        assertEquals(SleepImportResult(written = 0, ignored = 1, skippedInvalid = 0, skippedFuture = 0), result)
    }

    @Test
    fun sourceDeletedSessionComesBackWhenSourceSendsItAgain() = runTest {
        service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)
        service.importBatch(listOf(deletion("z1")), traceId)
        assertTrue(sessions().first().isEmpty())

        val result = service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)

        assertEquals(SleepImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        assertEquals(listOf("z1"), sessions().first().map { it.externalId })
    }

    @Test
    fun userDeletedSessionIsNotRestoredByReimport() = runTest {
        service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)
        assertTrue(repository.deleteSession(sessions().first().single().id, now))

        val result = service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)

        assertEquals(SleepImportResult(written = 0, ignored = 1, skippedInvalid = 0, skippedFuture = 0), result)
        assertTrue(sessions().first().isEmpty())
    }

    @Test
    fun allSkippedBatchTouchesNoStorage() = runTest {
        repository.failure = IllegalStateException("must not be called")

        val result = service.importBatch(listOf(session("bad", now - 1_000, now - 1_000)), traceId)

        assertEquals(SleepImportResult(written = 0, ignored = 0, skippedInvalid = 1, skippedFuture = 0), result)
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun mixedBatchIsOneImportCallWithAllWritesInEventOrder() = runTest {
        service.importBatch(listOf(session("old", now - 9_000, now - 8_000)), traceId)
        repository.importBatches.clear()

        service.importBatch(
            listOf(session("s1", now - 5_000, now - 1_000), deletion("old"), session("bad", now, now)),
            traceId,
        )

        val kinds = repository.importBatches.single().map { it::class.simpleName }
        assertEquals(listOf("Session", "SessionDeleted"), kinds)
    }

    @Test
    fun storageFailureIsLoggedOnceWithoutHealthData() = runTest {
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> {
            service.importBatch(listOf(session("secret-id", now - 5_000, now - 1_000)), traceId)
        }

        val record = logger.records.single()
        assertEquals("diary.sleep_write_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertTrue(!record.toString().contains("secret-id"))
    }

    @Test
    fun unexpectedRuntimeFailureIsWrappedAndLoggedOnce() = runTest {
        repository.failure = RuntimeException("boom")

        val thrown = assertFailsWith<DomainError.Storage> {
            service.importBatch(listOf(deletion("z1")), traceId)
        }

        assertSame(repository.failure, thrown.cause)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationIsRethrownUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)
        }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(sessions().first().isEmpty())
    }

    @Test
    fun fatalErrorIsRethrownUnlogged() = runTest {
        val fatal = AssertionError("fatal")
        repository.failure = fatal

        val thrown = assertFailsWith<AssertionError> {
            service.importBatch(listOf(session("z1", now - 5_000, now - 1_000)), traceId)
        }

        assertSame(fatal, thrown)
        assertTrue(logger.records.isEmpty())
    }

    private fun sessions() = repository.observeSessions(0, Long.MAX_VALUE)

    private fun time(utcMs: Long) = EventTime(utcMs, 3_600)

    private fun span(stage: SleepStage, startMs: Long, endMs: Long) = SleepStageSpan(stage, startMs, endMs)

    private fun deletion(externalId: String) =
        SleepSourceEvent.SessionDeleted(SourceId.HEALTH_CONNECT, externalId, eventTime = time(now))

    private fun session(
        externalId: String,
        startMs: Long,
        endMs: Long,
        stages: List<SleepStageSpan> = emptyList(),
    ) = SleepSourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = time(startMs),
        endUtcMs = endMs,
        stages = stages,
    )

    private companion object {
        const val DAY = 24 * 60 * 60_000L
    }
}
