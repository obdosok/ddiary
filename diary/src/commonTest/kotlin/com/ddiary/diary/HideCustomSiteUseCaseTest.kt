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

class HideCustomSiteUseCaseTest {
    private val harness = InjectionSiteTestHarness()

    @Test
    fun hidesACustomSiteWithoutDeletingIt() = runTest {
        val result = harness.hide(id = "custom-1", traceId = harness.traceId)

        val site = (result as CustomSiteResult.Hidden).site
        assertTrue(site.isHidden)
        assertEquals(listOf("custom-1" to true), harness.siteRepository.hiddenChanges)
        val stored = harness.siteRepository.observeSites().first().single { it.id == "custom-1" }
        assertTrue(stored.isHidden)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun refusesBuiltInsAndUnknownIds() = runTest {
        assertEquals(CustomSiteResult.NotCustom, harness.hide("abdomen", harness.traceId))
        assertEquals(CustomSiteResult.NotCustom, harness.hide("thigh", harness.traceId))
        assertEquals(CustomSiteResult.NotCustom, harness.hide("arm", harness.traceId))
        assertEquals(CustomSiteResult.NotCustom, harness.hide("missing", harness.traceId))
        assertTrue(harness.siteRepository.hiddenChanges.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("hide secret-value custom-1 failed")
        harness.siteRepository.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.hide("custom-1", harness.traceId)
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.injection_site_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertFalse(record.toString().contains("custom-1"))
        assertFalse(record.toString().contains("secret-value"))
        assertTrue(harness.siteRepository.hiddenChanges.isEmpty())
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.siteRepository.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.hide("custom-1", harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.siteRepository.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.hide("custom-1", harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
