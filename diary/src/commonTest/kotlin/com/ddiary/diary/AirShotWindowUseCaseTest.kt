package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.AirShotWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class AirShotWindowUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val repository = FakeSettingsRepository()
    private val traceId = TraceId("trace-1")
    private val observe = ObserveAirShotWindowUseCase(repository)
    private val set = SetAirShotWindowUseCase(repository, clock, logger)

    @Test
    fun observesTwoMinutesByDefaultAndFollowsUpdates() = runTest {
        assertEquals(AirShotWindow.DEFAULT, observe().first())

        val emissions = Channel<AirShotWindow>(Channel.UNLIMITED)
        backgroundScope.launch { observe().collect { emissions.send(it) } }
        runCurrent()
        assertEquals(AirShotWindow(2), emissions.receive())

        repository.setAirShotWindowMinutes(5)
        runCurrent()
        assertEquals(AirShotWindow(5), emissions.tryReceive().getOrNull())
    }

    @Test
    fun setsEachAllowedValueAndLogsNothing() = runTest {
        listOf(1, 2, 3, 5).forEach { minutes ->
            set(AirShotWindow(minutes), traceId)
            assertEquals(AirShotWindow(minutes), observe().first())
        }

        assertEquals(listOf(1, 2, 3, 5), repository.savedAirShotWindows)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun wrapsWriteFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("write secret-value 5 failed")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            set(AirShotWindow(5), traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(repository.savedAirShotWindows.isEmpty())
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation
        val thrownCancellation = assertFailsWith<CancellationException> {
            set(AirShotWindow(3), traceId)
        }
        assertSame(cancellation, thrownCancellation)

        val fatal = Error("fatal")
        repository.failure = fatal
        val thrownError = assertFailsWith<Error> {
            set(AirShotWindow(3), traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.savedAirShotWindows.isEmpty())
    }
}
