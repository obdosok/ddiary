package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class EditCustomInsulinUseCaseTest {
    private val harness = CustomInsulinTestHarness()

    @Test
    fun updatesNameAndTimingsOfACustomInsulinAndKeepsItsCategoryAndHiddenFlag() = runTest {
        harness.catalog.entries.value = harness.catalog.entries.value.map {
            if (it.id == "custom-bolus") it.copy(isHidden = true) else it
        }

        val result = harness.edit(
            id = "custom-bolus",
            name = "  Renamed Bolus ",
            category = InsulinCategory.BOLUS,
            timings = CustomInsulinTimings(onset = " ~5 min ", peak = "  ", duration = " 3 h "),
            traceId = harness.traceId,
        )

        val entry = (result as CustomInsulinResult.Saved).entry
        assertEquals("Renamed Bolus", entry.name)
        assertEquals(InsulinCategory.BOLUS, entry.category)
        assertEquals("~5 min", entry.onset)
        assertEquals(null, entry.peak)
        assertEquals("3 h", entry.totalDuration)
        assertTrue(entry.isHidden)
        assertEquals(listOf(entry to false), harness.catalog.updated)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun validatesTheNameExcludingItselfButIncludingHiddenEntries() = runTest {
        assertEquals(
            CustomInsulinResult.NameRequired,
            harness.edit("custom-bolus", " ", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId),
        )
        assertEquals(
            CustomInsulinResult.NameTooLong,
            harness.edit(
                "custom-bolus",
                "x".repeat(41),
                InsulinCategory.BOLUS,
                CustomInsulinTimings(),
                harness.traceId,
            ),
        )
        assertEquals(
            CustomInsulinResult.NameTaken,
            harness.edit("custom-bolus", "FIASP", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId),
        )
        assertEquals(
            CustomInsulinResult.NameTaken,
            harness.edit(
                "custom-bolus",
                "home basal",
                InsulinCategory.BOLUS,
                CustomInsulinTimings(),
                harness.traceId,
            ),
        )
        assertTrue(harness.catalog.updated.isEmpty())

        val selfCaseChange = harness.edit(
            "custom-bolus",
            "HOME BOLUS",
            InsulinCategory.BOLUS,
            CustomInsulinTimings(),
            harness.traceId,
        )
        assertEquals("HOME BOLUS", (selfCaseChange as CustomInsulinResult.Saved).entry.name)
    }

    @Test
    fun requiresACategory() = runTest {
        val result = harness.edit(
            "custom-bolus",
            "New Name",
            null,
            CustomInsulinTimings(),
            harness.traceId,
        )

        assertEquals(CustomInsulinResult.CategoryRequired, result)
        assertTrue(harness.catalog.updated.isEmpty())
    }

    @Test
    fun refusesBuiltInsAndUnknownIds() = runTest {
        assertEquals(
            CustomInsulinResult.NotCustom,
            harness.edit("fiasp", "Fiasp", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId),
        )
        assertEquals(
            CustomInsulinResult.NotCustom,
            harness.edit("missing", "Missing", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId),
        )
        assertTrue(harness.catalog.updated.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun changesCategoryWhenNoDoseUsesTheInsulin() = runTest {
        val result = harness.edit(
            id = "custom-bolus",
            name = "Now Basal",
            category = InsulinCategory.BASAL,
            timings = CustomInsulinTimings(),
            traceId = harness.traceId,
        )

        val entry = (result as CustomInsulinResult.Saved).entry
        assertEquals(InsulinCategory.BASAL, entry.category)
        assertEquals(listOf(entry to true), harness.catalog.updated)
    }

    @Test
    fun locksTheCategoryOnceADoseUsesTheInsulinButStillAllowsOtherEdits() = runTest {
        harness.insulin.usedInsulinIds += "custom-bolus"

        val locked = harness.edit(
            id = "custom-bolus",
            name = "Now Basal",
            category = InsulinCategory.BASAL,
            timings = CustomInsulinTimings(),
            traceId = harness.traceId,
        )
        assertEquals(CustomInsulinResult.TypeLocked, locked)
        assertTrue(harness.catalog.updated.isEmpty())

        val renamed = harness.edit(
            id = "custom-bolus",
            name = "Still Bolus",
            category = InsulinCategory.BOLUS,
            timings = CustomInsulinTimings(),
            traceId = harness.traceId,
        )
        assertEquals("Still Bolus", (renamed as CustomInsulinResult.Saved).entry.name)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("update secret-value Renamed failed")
        harness.catalog.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.edit(
                id = "custom-bolus",
                name = "Renamed",
                category = InsulinCategory.BOLUS,
                timings = CustomInsulinTimings(onset = "secret-onset"),
                traceId = harness.traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_catalog_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("Renamed"), rendered)
        assertFalse(rendered.contains("secret-onset"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(harness.catalog.updated.isEmpty())
    }

    @Test
    fun wrapsUsageLookupFailureWithTheSameEventCode() = runTest {
        harness.insulin.usageFailure = IllegalStateException("usage read failed")

        val error = assertFailsWith<DomainError.Storage> {
            harness.edit(
                id = "custom-bolus",
                name = "Renamed",
                category = InsulinCategory.BASAL,
                timings = CustomInsulinTimings(),
                traceId = harness.traceId,
            )
        }

        assertEquals("usage read failed", error.cause?.message)
        assertEquals("diary.insulin_catalog_write_failed", harness.logger.records.single().eventCode.value)
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.catalog.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.edit("custom-bolus", "Renamed", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.catalog.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.edit("custom-bolus", "Renamed", InsulinCategory.BOLUS, CustomInsulinTimings(), harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
