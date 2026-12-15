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

class AddCustomSiteUseCaseTest {
    private val harness = InjectionSiteTestHarness()

    @Test
    fun savesATrimmedCustomSiteWithAGeneratedId() = runTest {
        val result = harness.add(name = "  Thigh, left side  ", traceId = harness.traceId)

        val site = (result as CustomSiteResult.Saved).site
        assertEquals(CustomInjectionSite(id = "id-1", name = "Thigh, left side"), site)
        assertEquals(listOf(site), harness.siteRepository.inserted)
        assertFalse(site.isHidden)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun requiresANonBlankNameOfAtMostFortyCharacters() = runTest {
        assertEquals(
            CustomSiteResult.NameRequired,
            harness.add(name = "   ", traceId = harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NameTooLong,
            harness.add(name = "a".repeat(41), traceId = harness.traceId),
        )
        assertTrue(harness.siteRepository.inserted.isEmpty())

        val accepted = harness.add(name = "  " + "a".repeat(40) + "  ", traceId = harness.traceId)
        assertEquals("a".repeat(40), (accepted as CustomSiteResult.Saved).site.name)
    }

    @Test
    fun rejectsANameAlreadyUsedCaseInsensitivelyByACustomSiteIncludingHiddenOnes() = runTest {
        assertEquals(
            CustomSiteResult.NameTaken,
            harness.add(name = "left arm", traceId = harness.traceId),
        )
        assertEquals(
            CustomSiteResult.NameTaken,
            harness.add(name = " abdomen, LIPODYSTROPHY ZONE ", traceId = harness.traceId),
        )
        assertTrue(harness.siteRepository.inserted.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun builtInLabelsDoNotBlockACustomNameBecauseBuiltInsAreLocalizedInTheUi() = runTest {
        val result = harness.add(name = "Abdomen", traceId = harness.traceId)

        assertEquals("Abdomen", (result as CustomSiteResult.Saved).site.name)
    }

    @Test
    fun wrapsStorageFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("insert secret-value Thigh zone failed")
        harness.siteRepository.writeFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.add(name = "Thigh zone", traceId = harness.traceId)
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.injection_site_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(harness.clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("Thigh zone"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(harness.siteRepository.inserted.isEmpty())
    }

    @Test
    fun wrapsRepositoryReadFailureWithTheSameEventCode() = runTest {
        val cause = IllegalStateException("read failed")
        harness.siteRepository.readFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.add(name = "Thigh zone", traceId = harness.traceId)
        }

        assertSame(cause, error.cause)
        assertEquals(
            "diary.injection_site_write_failed",
            harness.logger.records.single().eventCode.value,
        )
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.siteRepository.writeFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.add(name = "Thigh zone", traceId = harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.siteRepository.writeFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.add(name = "Thigh zone", traceId = harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }
}
