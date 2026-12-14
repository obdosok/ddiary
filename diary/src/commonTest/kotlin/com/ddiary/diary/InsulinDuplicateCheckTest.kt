package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class InsulinDuplicateCheckTest {
    private val harness = InsulinTestHarness()
    private val service = harness.service
    private val repository = harness.repository
    private val base = harness.baseEventTime.utcEpochMs
    private val window = InsulinTestHarness.DUPLICATE_WINDOW_MS

    @Test
    fun duplicateWindowIsInclusiveAt45MinutesInBothDirections() = runTest {
        val existing = harness.existing()
        repository.existing += existing

        for (offset in listOf(-window, window)) {
            val result = service.record(inputAt(base + offset), harness.traceId)

            assertEquals(InsulinRecordResult.PossibleDuplicate(existing), result)
        }
        assertTrue(repository.saved.isEmpty())

        for (offset in listOf(-window - 1, window + 1)) {
            val result = service.record(inputAt(base + offset), harness.traceId)

            assertIs<InsulinRecordResult.Saved>(result)
        }
        assertEquals(2, repository.saved.size)
    }

    @Test
    fun savesSameDoseWhenCallerConfirmsDuplicate() = runTest {
        repository.existing += harness.existing()

        val result = service.record(harness.input().copy(duplicateConfirmed = true), harness.traceId)

        assertIs<InsulinRecordResult.Saved>(result)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun differentCategoryOrDoseIsNotADuplicate() = runTest {
        repository.existing += harness.existing(category = InsulinCategory.BOLUS, doseUnits = 4.0)

        val otherCategory = service.record(harness.input().copy(insulinId = InsulinTestHarness.LANTUS), harness.traceId)
        val otherDose = service.record(harness.input().copy(doseUnits = 4.5), harness.traceId)

        assertIs<InsulinRecordResult.Saved>(otherCategory)
        assertIs<InsulinRecordResult.Saved>(otherDose)
        assertEquals(2, repository.saved.size)
    }

    @Test
    fun reportsNfcSourceExistingRecordAsNfc() = runTest {
        val existing = harness.existing(source = SourceId.NFC_PEN)
        repository.existing += existing

        val result = service.record(harness.input(), harness.traceId)

        val duplicate = assertIs<InsulinRecordResult.PossibleDuplicate>(result)
        assertEquals(SourceId.NFC_PEN, duplicate.existing.source)
        assertEquals(existing, duplicate.existing)
    }

    @Test
    fun automaticAirShotImportIsSavedAndNotCheckedForDuplicates() = runTest {
        repository.existing += harness.existing()

        val result = service.record(
            harness.input().copy(source = SourceId.LOCAL_COMPANION, externalId = "ext-1", isAirShot = true),
            harness.traceId,
        )

        val saved = assertIs<InsulinRecordResult.Saved>(result).record
        assertTrue(saved.isAirShot)
        assertEquals(SourceId.LOCAL_COMPANION, saved.source)
        assertEquals("ext-1", saved.externalId)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun existingAirShotStillCountsAsPossibleDuplicate() = runTest {
        repository.existing += harness.existing(isAirShot = true)

        val result = service.record(harness.input(), harness.traceId)

        assertIs<InsulinRecordResult.PossibleDuplicate>(result)
        assertTrue(repository.saved.isEmpty())
    }

    private fun inputAt(utcEpochMs: Long): InsulinInput = harness.input().copy(
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 7200),
    )
}
