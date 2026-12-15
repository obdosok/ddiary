package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class RestoreRecordUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val useCase = RestoreRecordUseCase(glucoseRepository, insulinRepository, clock, logger)
    private val traceId = TraceId("trace-1")
    private val reading = GlucoseReading(
        id = "glucose-1",
        value = GlucoseValue.fromMgDl(126.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        source = SourceId.NFC_PEN,
        externalId = "ext-glucose-1",
        updatedAtMs = 1_699_999_001_000L,
    )
    private val dose = InsulinRecord(
        id = "insulin-1",
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.LOCAL_COMPANION,
        externalId = "ext-insulin-1",
        updatedAtMs = 1_699_999_001_000L,
    )

    @Test
    fun restoresDeletedGlucoseAndInsulinRecordsFromAnySource() = runTest {
        glucoseRepository.emit(listOf(reading))
        insulinRepository.existing += dose
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        insulinRepository.softDelete(dose.id, clock.epochMs)

        assertEquals(RecordActionResult.Done, useCase(RecordType.GLUCOSE, reading.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.INSULIN, dose.id, traceId))

        assertEquals(reading, glucoseRepository.findActiveById(reading.id))
        assertEquals(dose, insulinRepository.findActiveById(dose.id))
        assertEquals(listOf(reading.id), glucoseRepository.restoreCalls)
        assertEquals(listOf(dose.id), insulinRepository.restoreCalls)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun restoringAnActiveRecordIsANoOp() = runTest {
        glucoseRepository.emit(listOf(reading))
        insulinRepository.existing += dose

        assertEquals(RecordActionResult.Done, useCase(RecordType.GLUCOSE, reading.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.INSULIN, dose.id, traceId))

        assertTrue(glucoseRepository.restoreCalls.isEmpty())
        assertTrue(insulinRepository.restoreCalls.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun returnsNotFoundForMissingRecords() = runTest {
        assertEquals(RecordActionResult.NotFound, useCase(RecordType.GLUCOSE, "missing", traceId))
        assertEquals(RecordActionResult.NotFound, useCase(RecordType.INSULIN, "missing", traceId))

        assertTrue(glucoseRepository.deletedIds.isEmpty())
        assertTrue(insulinRepository.deletedIds.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storageFailureLogsOnceWithFixedCodeAndTraceIdWithoutHealthData() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        val cause = IllegalStateException("row 126.5 could not be restored")
        glucoseRepository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase(RecordType.GLUCOSE, reading.id, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.record_restore_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("126.5"), rendered)
        assertFalse(rendered.contains("could not be restored"), rendered)

        logger.records.clear()
        insulinRepository.existing += dose
        insulinRepository.softDelete(dose.id, clock.epochMs)
        insulinRepository.failure = IllegalStateException("row 4.5 could not be restored")
        assertFailsWith<DomainError.Storage> { useCase(RecordType.INSULIN, dose.id, traceId) }
        assertEquals("diary.record_restore_failed", logger.records.single().eventCode.value)
        assertEquals(traceId, logger.records.single().traceId)
    }

    @Test
    fun rethrowsCancellationAndFatalErrorWithoutLogging() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        glucoseRepository.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { useCase(RecordType.GLUCOSE, reading.id, traceId) }

        insulinRepository.existing += dose
        insulinRepository.softDelete(dose.id, clock.epochMs)
        insulinRepository.failure = AssertionError("fatal")
        assertFailsWith<AssertionError> { useCase(RecordType.INSULIN, dose.id, traceId) }

        assertTrue(logger.records.isEmpty())
    }
}
