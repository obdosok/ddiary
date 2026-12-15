package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.InjectionSite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class DefaultInjectionSiteUseCaseTest {
    private val harness = InjectionSiteTestHarness()

    @Test
    fun acceptsNullABuiltInOrAVisibleCustomSite() = runTest {
        assertEquals(
            DefaultInjectionSiteResult.Saved(null),
            harness.setDefault(null, harness.traceId),
        )
        assertEquals(
            DefaultInjectionSiteResult.Saved(InjectionSite.ABDOMEN),
            harness.setDefault(InjectionSite.ABDOMEN, harness.traceId),
        )
        assertEquals(
            DefaultInjectionSiteResult.Saved(InjectionSite.THIGH),
            harness.setDefault(InjectionSite.THIGH, harness.traceId),
        )
        assertEquals(
            DefaultInjectionSiteResult.Saved(InjectionSite.ARM),
            harness.setDefault(InjectionSite.ARM, harness.traceId),
        )
        assertEquals(
            DefaultInjectionSiteResult.Saved(InjectionSite("custom-1")),
            harness.setDefault(InjectionSite("custom-1"), harness.traceId),
        )
        assertEquals(
            listOf(null, InjectionSite.ABDOMEN, InjectionSite.THIGH, InjectionSite.ARM, InjectionSite("custom-1")),
            harness.settingsRepository.savedSites,
        )
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun rejectsHiddenAndUnknownCustomSitesWithoutWriting() = runTest {
        assertEquals(
            DefaultInjectionSiteResult.Rejected,
            harness.setDefault(InjectionSite("custom-2"), harness.traceId),
        )
        assertEquals(
            DefaultInjectionSiteResult.Rejected,
            harness.setDefault(InjectionSite("missing"), harness.traceId),
        )
        assertTrue(harness.settingsRepository.savedSites.isEmpty())
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun wrapsSettingWriteFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("write secret-value arm failed")
        harness.settingsRepository.siteFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.setDefault(InjectionSite.ARM, harness.traceId)
        }

        assertSame(cause, error.cause)
        val record = harness.logger.records.single()
        assertEquals(harness.traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("arm"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(harness.settingsRepository.savedSites.isEmpty())
    }

    @Test
    fun wrapsSiteLookupFailureWithTheSettingEventCode() = runTest {
        val cause = IllegalStateException("sites read failed")
        harness.siteRepository.readFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            harness.setDefault(InjectionSite("custom-1"), harness.traceId)
        }

        assertSame(cause, error.cause)
        assertEquals("diary.setting_write_failed", harness.logger.records.single().eventCode.value)
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        harness.settingsRepository.siteFailure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            harness.setDefault(InjectionSite.ARM, harness.traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        harness.settingsRepository.siteFailure = fatal
        val thrownError = assertFailsWith<Error> {
            harness.setDefault(InjectionSite.ARM, harness.traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun observesTheStoredDefaultAndFollowsUpdatesOnTheSameFlow() = runTest {
        val repository = FakeSettingsRepository(initialSite = InjectionSite.ABDOMEN)
        val useCase = ObserveDefaultInjectionSiteUseCase(repository)
        val emissions = Channel<InjectionSite?>(Channel.UNLIMITED)
        backgroundScope.launch {
            useCase().collect { emissions.send(it) }
        }
        runCurrent()
        assertEquals(InjectionSite.ABDOMEN, emissions.receive())

        repository.setDefaultInjectionSite(InjectionSite.ARM)
        runCurrent()

        assertEquals(InjectionSite.ARM, emissions.tryReceive().getOrNull())
    }
}
