package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class InsulinEntryServiceTest {
    private val harness = InsulinTestHarness()
    private val service = harness.service
    private val repository = harness.repository
    private val logger = harness.logger
    private val clock = harness.clock

    @Test
    fun savesManualRecordWithStampedIdCategoryDoseSiteAndProvenance() = runTest {
        val site = InjectionSite.ABDOMEN
        val result = service.record(
            harness.input().copy(injectionSite = site, injectionSide = InjectionSide.LEFT),
            harness.traceId,
        )

        val record = (result as InsulinRecordResult.Saved).record
        assertEquals("id-1", record.id)
        assertEquals(InsulinTestHarness.FIASP, record.insulinId)
        assertEquals(InsulinCategory.BOLUS, record.category)
        assertEquals(InsulinUnits(4.0), record.dose)
        assertEquals(harness.baseEventTime, record.eventTime)
        assertEquals(7200, record.eventTime.utcOffsetSeconds)
        assertEquals(site, record.injectionSite)
        assertEquals(InjectionSide.LEFT, record.injectionSide)
        assertFalse(record.isAirShot)
        assertEquals(SourceId.MANUAL, record.source)
        assertNull(record.externalId)
        assertEquals(clock.epochMs, record.updatedAtMs)
        assertEquals(listOf(record), repository.saved)
    }

    @Test
    fun derivesBasalCategoryAndAllowsMissingSiteAndSide() = runTest {
        val result = service.record(
            harness.input().copy(insulinId = InsulinTestHarness.LANTUS),
            harness.traceId,
        )

        val record = (result as InsulinRecordResult.Saved).record
        assertEquals(InsulinCategory.BASAL, record.category)
        assertNull(record.injectionSite)
        assertNull(record.injectionSide)
    }

    @Test
    fun rejectsNonPositiveAndNonFiniteDoses() = runTest {
        val invalid = listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (dose in invalid) {
            val error = assertFailsWith<DomainError.Validation> {
                service.record(harness.input().copy(doseUnits = dose), harness.traceId)
            }
            assertEquals(DomainError.Field.INSULIN_UNITS, error.field)
        }
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsUnknownCatalogInsulin() = runTest {
        val error = assertFailsWith<DomainError.Validation> {
            service.record(harness.input().copy(insulinId = "unknown"), harness.traceId)
        }

        assertEquals(DomainError.Field.INSULIN_ID, error.field)
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsEventTimeLaterThanClockNow() = runTest {
        val future = EventTime(utcEpochMs = clock.epochMs + 1, utcOffsetSeconds = 0)
        val error = assertFailsWith<DomainError.Validation> {
            service.record(harness.input().copy(eventTime = future), harness.traceId)
        }

        assertEquals(DomainError.Field.EVENT_TIME, error.field)
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsSideWithoutSiteAndNewManualAirShot() = runTest {
        val side = assertFailsWith<DomainError.Validation> {
            service.record(harness.input().copy(injectionSide = InjectionSide.RIGHT), harness.traceId)
        }
        assertEquals(DomainError.Field.INJECTION_SIDE, side.field)

        val airShot = assertFailsWith<DomainError.Validation> {
            service.record(harness.input().copy(isAirShot = true), harness.traceId)
        }
        assertEquals(DomainError.Field.AIR_SHOT, airShot.field)
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun wrapsSaveFailureAndLogsOneRedactedErrorWithoutHealthData() = runTest {
        val cause = IllegalStateException("row 4.5 abdomen out of bounds")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.record(
                harness.input().copy(doseUnits = 4.5, injectionSite = InjectionSite.ABDOMEN),
                harness.traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("4.5"), rendered)
        assertFalse(rendered.contains("abdomen"), rendered)
        assertFalse(rendered.contains("out of bounds"), rendered)
        assertTrue(repository.saved.isEmpty())
    }
}
