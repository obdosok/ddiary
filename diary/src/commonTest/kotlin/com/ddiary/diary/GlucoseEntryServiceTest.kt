package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseSourceFlag
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GlucoseEntryServiceTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val repository = FakeGlucoseRepository()
    private val service = GlucoseEntryService(repository, clock, idGenerator, logger)
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200)

    @Test
    fun logsManualReadingWithStampedIdSourceAndUpdatedAt() = runTest {
        val reading = service.record(manual(126.0), traceId)

        assertEquals("id-1", reading.id)
        assertEquals(126.0, reading.value.mgDl)
        assertEquals(SourceId.MANUAL, reading.source)
        assertEquals(clock.epochMs, reading.updatedAtMs)
        assertNull(reading.externalId)
        assertEquals(listOf(reading), repository.saved)
    }

    @Test
    fun preservesEventTimeUtcMsAndOffsetSeconds() = runTest {
        val reading = service.record(manual(126.0), traceId)

        assertEquals(eventTime, reading.eventTime)
        assertEquals(7200, reading.eventTime.utcOffsetSeconds)
    }

    @Test
    fun classifiesInRangeManualReadingAsOk() = runTest {
        assertEquals(GlucosePlausibilityStatus.OK, service.record(manual(126.0), traceId).status)
    }

    @Test
    fun savesConfirmedOutOfRangeManualReadingBelowRange() = runTest {
        val reading = service.record(manual(25.0, confirmed = true), traceId)

        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, reading.status)
        assertEquals(25.0, reading.value.mgDl)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun savesConfirmedOutOfRangeManualReadingAboveRange() = runTest {
        val reading = service.record(manual(600.0, confirmed = true), traceId)

        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, reading.status)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun rejectsUnconfirmedOutOfRangeWithoutWritingOrLogging() = runTest {
        val error = assertFailsWith<DomainError.Validation> { service.record(manual(25.0), traceId) }

        assertEquals(DomainError.Field.OUT_OF_RANGE_CONFIRMATION, error.field)
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsNonFiniteAndNonPositiveValues() = runTest {
        val invalid = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1.0, 0.0)
        for (mgDl in invalid) {
            val error = assertFailsWith<DomainError.Validation> { service.record(manual(mgDl), traceId) }
            assertEquals(DomainError.Field.GLUCOSE_VALUE, error.field)
        }
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsInvalidRawValueForAutomaticSourcesToo() = runTest {
        val error = assertFailsWith<DomainError.Validation> {
            service.record(automatic(Double.NaN, GlucoseSourceFlag.LO), traceId)
        }

        assertEquals(DomainError.Field.GLUCOSE_VALUE, error.field)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun mapsLoAndHiSourceFlags() = runTest {
        val lo = service.record(automatic(45.0, GlucoseSourceFlag.LO), traceId)
        val hi = service.record(automatic(45.0, GlucoseSourceFlag.HI), traceId)

        assertEquals(GlucosePlausibilityStatus.LO, lo.status)
        assertEquals(GlucosePlausibilityStatus.HI, hi.status)
    }

    @Test
    fun storesAutomaticImplausibleReadingWithoutConfirmation() = runTest {
        val reading = service.record(automatic(900.0), traceId)

        assertEquals(GlucosePlausibilityStatus.IMPLAUSIBLE, reading.status)
        assertEquals(900.0, reading.value.mgDl)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun neverClassifiesAutomaticOutOfRangeReadingAsOutOfRange() = runTest {
        assertEquals(GlucosePlausibilityStatus.IMPLAUSIBLE, service.record(automatic(25.0), traceId).status)
    }

    @Test
    fun preservesProvenanceSourceAndExternalId() = runTest {
        val reading = service.record(automatic(126.0, externalId = "ext-1"), traceId)

        assertEquals(SourceId.XDRIP, reading.source)
        assertEquals("ext-1", reading.externalId)
    }

    @Test
    fun wrapsRepositoryFailureInDomainErrorStorage() = runTest {
        val cause = IllegalStateException("disk full")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> { service.record(manual(126.0), traceId) }

        assertSame(cause, error.cause)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun logsOneRedactedErrorWithCallerTraceIdAndEventCode() = runTest {
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> { service.record(manual(126.0), traceId) }

        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.glucose_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(clock.epochMs, record.utcEpochMs)
    }

    @Test
    fun logRecordNeverContainsTheGlucoseValue() = runTest {
        repository.failure = IllegalStateException("row 126.5 out of bounds")

        assertFailsWith<DomainError.Storage> { service.record(manual(126.5), traceId) }

        val rendered = logger.records.single().toString()
        assertFalse(rendered.contains("126.5"), rendered)
        assertFalse(rendered.contains("out of bounds"), rendered)
    }

    @Test
    fun rethrowsCancellationWithoutLoggingOrWrapping() = runTest {
        repository.failure = CancellationException("collector cancelled")

        assertFailsWith<CancellationException> { service.record(manual(126.0), traceId) }

        assertTrue(logger.records.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun rethrowsFatalErrorWithoutLoggingOrWrapping() = runTest {
        repository.failure = AssertionError("fatal")

        assertFailsWith<AssertionError> { service.record(manual(126.0), traceId) }

        assertTrue(logger.records.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun editUpdatesValueClassificationTimeAndUpdatedAtKeepingIdentityAndProvenance() = runTest {
        val seeded = service.record(automatic(126.0, externalId = "ext-1"), traceId)
        clock.epochMs += 5_000
        val newTime = EventTime(utcEpochMs = eventTime.utcEpochMs - 60_000, utcOffsetSeconds = -3_600)

        val updated = service.edit(
            id = seeded.id,
            input = GlucoseEdit(mgDl = 180.0, eventTime = newTime),
            traceId = traceId,
        )

        assertEquals("id-1", updated.id)
        assertEquals(SourceId.XDRIP, updated.source)
        assertEquals("ext-1", updated.externalId)
        assertEquals(180.0, updated.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OK, updated.status)
        assertEquals(newTime, updated.eventTime)
        assertEquals(clock.epochMs, updated.updatedAtMs)
        assertEquals(listOf(updated), repository.updated)
        assertTrue(repository.saved.single() == seeded)
    }

    @Test
    fun editReclassifiesManualValueAndRequiresOutOfRangeConfirmation() = runTest {
        val seeded = service.record(manual(126.0), traceId)
        val edit = GlucoseEdit(mgDl = 25.0, eventTime = eventTime)

        val refused = assertFailsWith<DomainError.Validation> {
            service.edit(seeded.id, edit, traceId)
        }
        assertEquals(DomainError.Field.OUT_OF_RANGE_CONFIRMATION, refused.field)
        assertTrue(repository.updated.isEmpty())

        val updated = service.edit(seeded.id, edit.copy(outOfRangeConfirmed = true), traceId)
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, updated.status)
        assertEquals(25.0, updated.value.mgDl)
        assertEquals(1, repository.updated.size)
    }

    @Test
    fun editTimeOnlyKeepsStoredLoAndHiStatusAndValueEditReclassifies() = runTest {
        val lo = service.record(automatic(45.0, GlucoseSourceFlag.LO), traceId)
        val hi = service.record(automatic(45.0, GlucoseSourceFlag.HI), traceId)
        val newTime = EventTime(
            utcEpochMs = eventTime.utcEpochMs - 60_000,
            utcOffsetSeconds = eventTime.utcOffsetSeconds,
        )

        val loTimeEdit = service.edit(lo.id, GlucoseEdit(mgDl = 45.0, eventTime = newTime), traceId)
        val hiTimeEdit = service.edit(hi.id, GlucoseEdit(mgDl = 45.0, eventTime = newTime), traceId)
        val valueEdit = service.edit(lo.id, GlucoseEdit(mgDl = 126.0, eventTime = newTime), traceId)

        assertEquals(GlucosePlausibilityStatus.LO, loTimeEdit.status)
        assertEquals(GlucosePlausibilityStatus.HI, hiTimeEdit.status)
        assertEquals(GlucosePlausibilityStatus.OK, valueEdit.status)
    }

    @Test
    fun editRejectsInvalidValuesAndFutureTime() = runTest {
        val seeded = service.record(manual(126.0), traceId)
        for (mgDl in listOf(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0)) {
            val error = assertFailsWith<DomainError.Validation> {
                service.edit(seeded.id, GlucoseEdit(mgDl = mgDl, eventTime = eventTime), traceId)
            }
            assertEquals(DomainError.Field.GLUCOSE_VALUE, error.field)
        }
        val future = EventTime(utcEpochMs = clock.epochMs + 1, utcOffsetSeconds = 0)
        val recordError = assertFailsWith<DomainError.Validation> {
            service.record(manual(126.0).copy(eventTime = future), traceId)
        }
        assertEquals(DomainError.Field.EVENT_TIME, recordError.field)
        val timeError = assertFailsWith<DomainError.Validation> {
            service.edit(seeded.id, GlucoseEdit(mgDl = 126.0, eventTime = future), traceId)
        }
        assertEquals(DomainError.Field.EVENT_TIME, timeError.field)
        assertTrue(repository.saved.size == 1)
        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editMissingOrSoftDeletedReadingReturnsNotFound() = runTest {
        assertFailsWith<DomainError.NotFound> {
            service.edit("missing", GlucoseEdit(mgDl = 126.0, eventTime = eventTime), traceId)
        }

        val seeded = service.record(manual(126.0), traceId)
        repository.deletedIds += seeded.id
        assertFailsWith<DomainError.NotFound> {
            service.edit(seeded.id, GlucoseEdit(mgDl = 126.0, eventTime = eventTime), traceId)
        }
        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editStorageFailureLogsOnceWithTraceIdAndNoHealthData() = runTest {
        val seeded = service.record(manual(126.0), traceId)
        repository.failure = IllegalStateException("row 180.5 out of bounds")

        val error = assertFailsWith<DomainError.Storage> {
            service.edit(seeded.id, GlucoseEdit(mgDl = 180.5, eventTime = eventTime), traceId)
        }

        assertSame(repository.failure, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.glucose_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertFalse(record.toString().contains("180.5"))
        assertFalse(record.toString().contains("out of bounds"))
        assertTrue(repository.updated.isEmpty())
    }

    private fun manual(mgDl: Double, confirmed: Boolean = false): GlucoseInput =
        GlucoseInput(
            mgDl = mgDl,
            eventTime = eventTime,
            source = SourceId.MANUAL,
            outOfRangeConfirmed = confirmed,
        )

    private fun automatic(
        mgDl: Double,
        sourceFlag: GlucoseSourceFlag? = null,
        externalId: String? = null,
    ): GlucoseInput = GlucoseInput(
        mgDl = mgDl,
        eventTime = eventTime,
        source = SourceId.XDRIP,
        externalId = externalId,
        sourceFlag = sourceFlag,
    )
}
