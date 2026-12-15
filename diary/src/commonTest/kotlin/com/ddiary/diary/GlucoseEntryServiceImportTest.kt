package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseSourceEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class GlucoseEntryServiceImportTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val repository = FakeGlucoseRepository()
    private val service = GlucoseEntryService(repository, clock, idGenerator, logger)
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7_200)

    @Test
    fun importsActiveEventWithClassificationProvenanceRevisionAndChannel() = runTest {
        val event = active(mgDl = 126.0, externalId = "ext-1", revision = 3, channel = "libre_ble")

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(GlucoseImportResult(written = 1, ignored = 0, skippedInvalid = 0), result)
        assertEquals(1, repository.importBatches.size)
        val write = repository.importBatches.single().single() as GlucoseImportWrite.Active
        val reading = write.reading
        assertEquals("id-1", reading.id)
        assertEquals(126.0, reading.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OK, reading.status)
        assertEquals(eventTime, reading.eventTime)
        assertEquals(SourceId.LOCAL_COMPANION, reading.source)
        assertEquals("ext-1", reading.externalId)
        assertEquals(3, reading.sourceRevision)
        assertEquals("libre_ble", reading.sourceChannel)
        assertEquals(clock.epochMs, reading.updatedAtMs)
        assertEquals(listOf(reading), repository.saved)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storesRawMgDlWithoutDisplayRounding() = runTest {
        val rawMgDl = 123.456789

        service.importBatch(listOf(active(mgDl = rawMgDl, externalId = "ext-1")), traceId)

        assertEquals(rawMgDl, repository.saved.single().value.mgDl)
    }

    @Test
    fun automaticValuesOutsideThePlausibleRangeAreStoredAsImplausibleNotSkipped() = runTest {
        val result = service.importBatch(
            listOf(
                active(mgDl = 900.0, externalId = "high"),
                active(mgDl = 10.0, externalId = "low"),
            ),
            traceId,
        )

        assertEquals(GlucoseImportResult(written = 2, ignored = 0, skippedInvalid = 0), result)
        val statuses = repository.saved.map { it.status }
        assertEquals(listOf(GlucosePlausibilityStatus.IMPLAUSIBLE, GlucosePlausibilityStatus.IMPLAUSIBLE), statuses)
        assertEquals(listOf(900.0, 10.0), repository.saved.map { it.value.mgDl })
    }

    @Test
    fun nonFiniteAndNonPositiveValuesAreSkippedAndCountedWithoutFailingTheBatch() = runTest {
        val invalid = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.0, -1.0)
        val events = invalid.mapIndexed { index, mgDl ->
            active(mgDl = mgDl, externalId = "invalid-$index")
        } + active(mgDl = 126.0, externalId = "valid")
        val loggerBefore = logger.records.size

        val result = service.importBatch(events, traceId)

        assertEquals(GlucoseImportResult(written = 1, ignored = 0, skippedInvalid = invalid.size), result)
        assertEquals(1, repository.importBatches.size)
        val imported = repository.importBatches.single()
        assertEquals(1, imported.size)
        assertEquals("valid", (imported.single() as GlucoseImportWrite.Active).reading.externalId)
        assertEquals(listOf(126.0), repository.saved.map { it.value.mgDl })
        assertEquals(loggerBefore, logger.records.size)
    }

    @Test
    fun activeEventMoreThanSixtySecondsAheadIsSkippedAndCounted() = runTest {
        val allowed = active(mgDl = 126.0, externalId = "allowed").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_000, utcOffsetSeconds = 0),
        )
        val future = active(mgDl = 130.0, externalId = "future").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_001, utcOffsetSeconds = 0),
        )

        val result = service.importBatch(listOf(future, allowed), traceId)

        assertEquals(
            GlucoseImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 1),
            result,
        )
        assertEquals(listOf("allowed"), repository.saved.map { it.externalId })
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun implausibleActiveRowIsFindableAndDeletableButHiddenFromStandardQueries() = runTest {
        service.importBatch(listOf(active(mgDl = 900.0, externalId = "imp")), traceId)
        val id = repository.saved.single().id

        assertEquals(GlucosePlausibilityStatus.IMPLAUSIBLE, repository.findActiveById(id)?.status)
        assertTrue(repository.observeReadings().first().isEmpty())
        assertTrue(repository.observeReadingsBetween(0, clock.epochMs + 1).first().isEmpty())
        assertTrue(repository.softDelete(id, 5_000))
        assertNull(repository.findActiveById(id))
        assertTrue(repository.restore(id))
        assertEquals(id, repository.findActiveById(id)?.id)
        assertTrue(repository.observeReadings().first().isEmpty())
    }

    @Test
    fun allInvalidBatchReturnsCountsWithoutTouchingTheRepository() = runTest {
        val result = service.importBatch(
            listOf(active(mgDl = 0.0, externalId = "a"), active(mgDl = Double.NaN, externalId = "b")),
            traceId,
        )

        assertEquals(GlucoseImportResult(written = 0, ignored = 0, skippedInvalid = 2), result)
        assertTrue(repository.importBatches.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun emptyBatchReturnsZerosWithoutTouchingTheRepository() = runTest {
        assertEquals(
            GlucoseImportResult(written = 0, ignored = 0, skippedInvalid = 0),
            service.importBatch(emptyList(), traceId),
        )
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun deletedEventMapsToSourceDeletionWithClockTimestamps() = runTest {
        service.importBatch(listOf(active(mgDl = 126.0, externalId = "ext-1", revision = 1)), traceId)
        val event = GlucoseSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "ext-1",
            sourceRevision = 4,
            eventTime = eventTime,
        )

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(GlucoseImportResult(written = 1, ignored = 0, skippedInvalid = 0), result)
        assertEquals(
            GlucoseImportWrite.Deleted(
                source = SourceId.LOCAL_COMPANION,
                externalId = "ext-1",
                sourceRevision = 4,
                updatedAtMs = clock.epochMs,
                deletedAtMs = clock.epochMs,
            ),
            repository.importBatches.last().single(),
        )
        assertTrue(repository.observeReadings().first().isEmpty())
    }

    @Test
    fun mixedBatchCountsWrittenIgnoredAndSkipped() = runTest {
        service.importBatch(
            listOf(active(mgDl = 126.0, externalId = "ext-1", revision = 1)),
            traceId,
        )
        clock.epochMs += 1_000
        val result = service.importBatch(
            listOf(
                active(mgDl = 130.0, externalId = "ext-1", revision = 1),
                active(mgDl = -5.0, externalId = "bad"),
                active(mgDl = 140.0, externalId = "ext-2", revision = 1),
            ),
            traceId,
        )

        assertEquals(GlucoseImportResult(written = 1, ignored = 1, skippedInvalid = 1), result)
    }

    @Test
    fun storageFailureLogsOnceWithoutHealthDataAndSurfacesAsStorage() = runTest {
        val cause = IllegalStateException("could not store 126.5 mg/dL")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.importBatch(listOf(active(mgDl = 126.5, externalId = "ext-1")), traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.glucose_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertFalse(record.toString().contains("126.5"))
        assertFalse(record.toString().contains("could not store"))
    }

    @Test
    fun rethrowsCancellationWithoutLoggingOrWrapping() = runTest {
        repository.failure = CancellationException("collector cancelled")

        assertFailsWith<CancellationException> {
            service.importBatch(listOf(active(mgDl = 126.0, externalId = "ext-1")), traceId)
        }

        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rethrowsFatalErrorWithoutLoggingOrWrapping() = runTest {
        repository.failure = AssertionError("fatal")

        assertFailsWith<AssertionError> {
            service.importBatch(listOf(active(mgDl = 126.0, externalId = "ext-1")), traceId)
        }

        assertTrue(logger.records.isEmpty())
    }

    private fun active(
        mgDl: Double,
        externalId: String,
        revision: Long? = 1,
        channel: String? = "libre_ble",
    ): GlucoseSourceEvent.Active = GlucoseSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = revision,
        eventTime = eventTime,
        mgDl = mgDl,
        sourceChannel = channel,
    )
}
