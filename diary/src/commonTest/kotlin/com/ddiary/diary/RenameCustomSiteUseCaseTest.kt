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
import kotlinx.coroutines.test.runTest

class RenameCustomSiteUseCaseTest {
    private val harness = InjectionSiteTestHarness()

    @Test
    fun renamesACustomSiteTrimmedAndKeepsItsIdAndHiddenFlag() = runTest {
        val result = harness.rename(
            id = "custom-2",
            name = "  Right arm  ",
            traceId = harness.traceId,
        )

        val site = (result as CustomSiteResult.Saved).site
        assertEquals(CustomInjectionSite("custom-2", "Right arm", isHidden = true), site)
        assertEquals(listOf("custom-2" to "Right arm"), harness.siteRepository.renamed)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun validatesTheNameExcludingItselfButIncludingHiddenSites() = runTest {
        assertEquals(
            CustomSiteResult.NameRequired,
            harness.rename("custom-1", " ", harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NameTooLong,
            harness.rename("custom-1", "x".repeat(41), harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NameTaken,
            harness.rename("custom-1", "LEFT ARM", harness.traceId),
        )
        assertTrue(harness.siteRepository.renamed.isEmpty())

        val selfCaseChange = harness.rename("custom-1", "ABDOMEN, LIPODYSTROPHY ZONE", harness.traceId)
        assertEquals(
            "ABDOMEN, LIPODYSTROPHY ZONE",
            (selfCaseChange as CustomSiteResult.Saved).site.name,
        )
    }

    @Test
    fun refusesBuiltInsAndUnknownIds() = runTest {
        assertEquals(
            CustomSiteResult.NotCustom,
            harness.rename("abdomen", "Renamed", harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NotCustom,
            harness.rename("thigh", "Renamed", harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NotCustom,
            harness.rename("arm", "Renamed", harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NotCustom,
            harness.rename("missing", "Renamed", harness.traceId),
        )
        assertTrue(harness.siteRepository.renamed.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("rename secret-value Right arm failed")
        harness.siteRepository.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.rename(id = "custom-1", name = "Right arm", traceId = harness.traceId)
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.injection_site_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("Right arm"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.siteRepository.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.rename("custom-1", "New name", harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.siteRepository.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.rename("custom-1", "New name", harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
