package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.glucose.DisplayUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class UpdateDisplayUnitUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val repository = FakeSettingsRepository()
    private val traceId = TraceId("trace-1")
    private val useCase = UpdateDisplayUnitUseCase(repository, clock, logger)

    @Test
    fun savesTheDisplayUnitAndLogsNothing() = runTest {
        useCase(DisplayUnit.MMOL_L, traceId)

        assertEquals(listOf(DisplayUnit.MMOL_L), repository.saved)
        assertEquals(DisplayUnit.MMOL_L, repository.observeDisplayUnit().first())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun wrapsWriteFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("write secret-value MMOL_L")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase(DisplayUnit.MMOL_L, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("MMOL_L"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun rethrowsCancellationUnchangedAndLogsNothing() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            useCase(DisplayUnit.MMOL_L, traceId)
        }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun rethrowsErrorUnchangedAndLogsNothing() = runTest {
        val fatal = Error("fatal")
        repository.failure = fatal

        val thrown = assertFailsWith<Error> {
            useCase(DisplayUnit.MMOL_L, traceId)
        }

        assertSame(fatal, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }
}
