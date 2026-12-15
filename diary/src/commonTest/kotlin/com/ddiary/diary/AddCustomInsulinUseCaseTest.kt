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

class AddCustomInsulinUseCaseTest {
    private val harness = CustomInsulinTestHarness()

    @Test
    fun savesTrimmedCustomInsulinWithGeneratedIdAndNormalizedTimings() = runTest {
        val result = harness.add(
            name = "  My Bolus  ",
            category = InsulinCategory.BOLUS,
            timings = CustomInsulinTimings(onset = "  ~10 min ", peak = "   ", duration = " 2-3 h "),
            traceId = harness.traceId,
        )

        val entry = (result as CustomInsulinResult.Saved).entry
        assertEquals(
            CustomInsulinTestHarness.custom(
                id = "id-1",
                name = "My Bolus",
                category = InsulinCategory.BOLUS,
            ).copy(onset = "~10 min", peak = null, totalDuration = "2-3 h"),
            entry,
        )
        assertEquals(listOf(entry), harness.catalog.inserted)
        assertFalse(entry.isBuiltIn)
        assertFalse(entry.isHidden)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun requiresANonBlankNameOfAtMostFortyCharacters() = runTest {
        assertEquals(
            CustomInsulinResult.NameRequired,
            harness.add(name = "   ", category = InsulinCategory.BOLUS, traceId = harness.traceId),
        )
        assertEquals(
            CustomInsulinResult.NameTooLong,
            harness.add(name = "a".repeat(41), category = InsulinCategory.BOLUS, traceId = harness.traceId),
        )
        assertTrue(harness.catalog.inserted.isEmpty())

        val accepted = harness.add(
            name = "  " + "a".repeat(40) + "  ",
            category = InsulinCategory.BOLUS,
            traceId = harness.traceId,
        )
        assertEquals("a".repeat(40), (accepted as CustomInsulinResult.Saved).entry.name)
    }

    @Test
    fun rejectsANameAlreadyUsedCaseInsensitivelyIncludingHiddenEntries() = runTest {
        assertEquals(
            CustomInsulinResult.NameTaken,
            harness.add(name = "fiasp", category = InsulinCategory.BOLUS, traceId = harness.traceId),
        )
        assertEquals(
            CustomInsulinResult.NameTaken,
            harness.add(name = " home basal ", category = InsulinCategory.BOLUS, traceId = harness.traceId),
        )
        assertTrue(harness.catalog.inserted.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun requiresACategory() = runTest {
        val result = harness.add(name = "New Insulin", category = null, traceId = harness.traceId)

        assertEquals(CustomInsulinResult.CategoryRequired, result)
        assertTrue(harness.catalog.inserted.isEmpty())
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("insert secret-value My Bolus failed")
        harness.catalog.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.add(
                name = "My Bolus",
                category = InsulinCategory.BOLUS,
                traceId = harness.traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_catalog_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(harness.clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("My Bolus"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(harness.catalog.inserted.isEmpty())
    }

    @Test
    fun wrapsCatalogReadFailureWithTheSameEventCode() = runTest {
        val cause = IllegalStateException("read failed")
        harness.catalog.readFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.add(name = "My Bolus", category = InsulinCategory.BOLUS, traceId = harness.traceId)
        }

        assertSame(cause, error.cause)
        assertEquals("diary.insulin_catalog_write_failed", harness.logger.records.single().eventCode.value)
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.catalog.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.add(name = "My Bolus", category = InsulinCategory.BOLUS, traceId = harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.catalog.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.add(name = "My Bolus", category = InsulinCategory.BOLUS, traceId = harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
