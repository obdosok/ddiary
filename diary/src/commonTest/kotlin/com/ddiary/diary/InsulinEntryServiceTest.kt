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

    @Test
    fun editChangesDoseInsulinSiteSideTimeAndAirShotKeepingIdentityAndProvenance() = runTest {
        val seeded = harness.existing(source = SourceId.NFC_PEN).copy(externalId = "ext-1")
        repository.existing += seeded
        clock.epochMs += 5_000
        val newTime = EventTime(utcEpochMs = harness.baseEventTime.utcEpochMs - 60_000, utcOffsetSeconds = 7200)

        val updated = service.edit(
            id = seeded.id,
            input = InsulinEdit(
                insulinId = InsulinTestHarness.HUMALOG,
                doseUnits = 6.5,
                eventTime = newTime,
                injectionSite = InjectionSite.THIGH,
                injectionSide = InjectionSide.RIGHT,
                isAirShot = true,
            ),
            traceId = harness.traceId,
        )

        assertEquals("existing-1", updated.id)
        assertEquals(SourceId.NFC_PEN, updated.source)
        assertEquals("ext-1", updated.externalId)
        assertEquals(InsulinTestHarness.HUMALOG, updated.insulinId)
        assertEquals(InsulinCategory.BOLUS, updated.category)
        assertEquals(InsulinUnits(6.5), updated.dose)
        assertEquals(newTime, updated.eventTime)
        assertEquals(InjectionSite.THIGH, updated.injectionSite)
        assertEquals(InjectionSide.RIGHT, updated.injectionSide)
        assertTrue(updated.isAirShot)
        assertEquals(clock.epochMs, updated.updatedAtMs)
        assertTrue(repository.saved.isEmpty())

        val cleared = service.edit(
            id = seeded.id,
            input = InsulinEdit(InsulinTestHarness.FIASP, 4.0, harness.baseEventTime),
            traceId = harness.traceId,
        )

        assertNull(cleared.injectionSite)
        assertNull(cleared.injectionSide)
        assertEquals(listOf(updated, cleared), repository.updated)
    }

    @Test
    fun editNeverRunsTheDuplicateCheck() = runTest {
        val seeded = harness.existing()
        repository.existing += seeded
        repository.existing += harness.existing().copy(id = "existing-2")

        val updated = service.edit(
            id = seeded.id,
            input = InsulinEdit(
                insulinId = InsulinTestHarness.FIASP,
                doseUnits = 4.0,
                eventTime = harness.baseEventTime,
            ),
            traceId = harness.traceId,
        )

        assertEquals(seeded.id, updated.id)
        assertEquals(0, repository.duplicateChecks)
        assertEquals(listOf(updated), repository.updated)
    }

    @Test
    fun editValidatesDoseInsulinSiteAndFutureTime() = runTest {
        repository.existing += harness.existing()
        val base = InsulinEdit(InsulinTestHarness.FIASP, 4.0, harness.baseEventTime)
        for (dose in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val error = assertFailsWith<DomainError.Validation> {
                service.edit("existing-1", base.copy(doseUnits = dose), harness.traceId)
            }
            assertEquals(DomainError.Field.INSULIN_UNITS, error.field)
        }
        val unknown = assertFailsWith<DomainError.Validation> {
            service.edit("existing-1", base.copy(insulinId = "unknown"), harness.traceId)
        }
        assertEquals(DomainError.Field.INSULIN_ID, unknown.field)
        val category = assertFailsWith<DomainError.Validation> {
            service.edit("existing-1", base.copy(insulinId = InsulinTestHarness.LANTUS), harness.traceId)
        }
        assertEquals(DomainError.Field.INSULIN_ID, category.field)
        val side = assertFailsWith<DomainError.Validation> {
            service.edit("existing-1", base.copy(injectionSide = InjectionSide.LEFT), harness.traceId)
        }
        assertEquals(DomainError.Field.INJECTION_SIDE, side.field)
        val future = EventTime(utcEpochMs = clock.epochMs + 1, utcOffsetSeconds = 0)
        val time = assertFailsWith<DomainError.Validation> {
            service.edit("existing-1", base.copy(eventTime = future), harness.traceId)
        }
        assertEquals(DomainError.Field.EVENT_TIME, time.field)
        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editMissingOrSoftDeletedDoseReturnsNotFound() = runTest {
        assertFailsWith<DomainError.NotFound> {
            service.edit(
                "missing",
                InsulinEdit(InsulinTestHarness.FIASP, 4.0, harness.baseEventTime),
                harness.traceId,
            )
        }

        repository.existing += harness.existing()
        repository.deletedIds += "existing-1"
        assertFailsWith<DomainError.NotFound> {
            service.edit(
                "existing-1",
                InsulinEdit(InsulinTestHarness.FIASP, 4.0, harness.baseEventTime),
                harness.traceId,
            )
        }
        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editStorageFailureLogsOnceWithTraceIdAndNoHealthData() = runTest {
        repository.existing += harness.existing()
        val cause = IllegalStateException("row 6.5 thigh out of bounds")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.edit(
                "existing-1",
                InsulinEdit(
                    insulinId = InsulinTestHarness.FIASP,
                    doseUnits = 6.5,
                    eventTime = harness.baseEventTime,
                    injectionSite = InjectionSite.THIGH,
                ),
                harness.traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("6.5"), rendered)
        assertFalse(rendered.contains("thigh"), rendered)
        assertFalse(rendered.contains("out of bounds"), rendered)
        assertTrue(repository.updated.isEmpty())
    }
}
