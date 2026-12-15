package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.domain.DomainError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class HideCustomInsulinUseCaseTest {
    private val harness = CustomInsulinTestHarness()

    @Test
    fun hidesACustomInsulinWithoutDeletingIt() = runTest {
        val result = harness.hide(id = "custom-bolus", traceId = harness.traceId)

        val entry = (result as CustomInsulinResult.Hidden).entry
        assertTrue(entry.isHidden)
        assertEquals(listOf("custom-bolus" to true), harness.catalog.hiddenChanges)
        val stored = harness.catalog.observeEntries().first().single { it.id == "custom-bolus" }
        assertTrue(stored.isHidden)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun refusesBuiltInsAndUnknownIds() = runTest {
        assertEquals(CustomInsulinResult.NotCustom, harness.hide("fiasp", harness.traceId))
        assertEquals(CustomInsulinResult.NotCustom, harness.hide("missing", harness.traceId))
        assertTrue(harness.catalog.hiddenChanges.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("hide secret-value custom-bolus failed")
        harness.catalog.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.hide("custom-bolus", harness.traceId)
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_catalog_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertFalse(record.toString().contains("custom-bolus"))
        assertFalse(record.toString().contains("secret-value"))
        assertTrue(harness.catalog.hiddenChanges.isEmpty())
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.catalog.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.hide("custom-bolus", harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.catalog.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.hide("custom-bolus", harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
