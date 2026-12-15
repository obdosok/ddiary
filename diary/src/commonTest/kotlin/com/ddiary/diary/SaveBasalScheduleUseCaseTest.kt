package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SaveBasalScheduleUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val repository = FakeBasalScheduleRepository()
    private val traceId = TraceId("trace-1")
    private val useCase = SaveBasalScheduleUseCase(repository, clock, logger)
    private val schedule = BasalSchedule(
        insulinId = "tresiba",
        doses = listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75))),
    )

    @Test
    fun savesTheScheduleAndLogsNothing() = runTest {
        useCase(schedule, traceId)

        assertEquals(listOf<BasalSchedule?>(schedule), repository.saved)
        assertEquals(schedule, repository.observeSchedule().first())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun savesOffAndLogsNothing() = runTest {
        useCase(null, traceId)

        assertEquals(listOf<BasalSchedule?>(null), repository.saved)
        assertNull(repository.observeSchedule().first())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun wrapsWriteFailureAndLogsOneRedactedErrorWithoutValues() = runTest {
        val cause = IllegalStateException("write secret-value 13.75 tresiba")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase(schedule, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.basal_schedule_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("13.75"), rendered)
        assertFalse(rendered.contains("tresiba"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(repository.saved.isEmpty())
        assertNull(repository.observeSchedule().first())
    }

    @Test
    fun rethrowsCancellationUnchangedAndLogsNothing() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            useCase(schedule, traceId)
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
            useCase(schedule, traceId)
        }

        assertSame(fatal, thrown)
        assertTrue(logger.records.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }
}
