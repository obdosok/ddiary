package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class RememberPenUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val registry = FakePenRegistry()
    private val useCase = RememberPenUseCase(registry, clock, logger)
    private val traceId = TraceId("trace-1")

    @Test
    fun remembersThePenWithTheChosenInsulinAndTheCurrentTime() = runTest {
        useCase("SERIAL-1234", "NovoPen 6", "fiasp", traceId)

        assertEquals(
            listOf(RememberedPen("SERIAL-1234", "NovoPen 6", "fiasp", clock.epochMs)),
            registry.remembered,
        )
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun logsOneRedactedErrorWhenStorageFails() = runTest {
        val cause = IllegalStateException("write SERIAL-1234 failed")
        registry.failure = cause

        val error = assertFailsWith<DomainError.Storage> { useCase("SERIAL-1234", "NovoPen 6", "fiasp", traceId) }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertFalse(record.toString().contains("SERIAL-1234"))
    }

    @Test
    fun rethrowsCancellationUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        registry.failure = cancellation

        val thrown = assertFailsWith<CancellationException> { useCase("SERIAL-1234", "NovoPen 6", "fiasp", traceId) }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
    }
}
