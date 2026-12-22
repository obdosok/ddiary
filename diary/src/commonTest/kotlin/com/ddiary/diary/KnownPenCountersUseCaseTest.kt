package com.ddiary.diary

import com.ddiary.common.TraceId
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class KnownPenCountersUseCaseTest {
    private val registry = FakePenRegistry()
    private val logger = FakeLogger()
    private val useCase = KnownPenCountersUseCase(registry, FakeClock(epochMs = 1_000), logger)

    @Test
    fun givesTheRegistryCounters() = runTest {
        registry.counters = mapOf("serial-1" to 100L)

        assertEquals(mapOf("serial-1" to 100L), useCase(TraceId("trace-1")))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun aStorageFailureGivesNoCounterAndIsLoggedOnce() = runTest {
        registry.failure = IllegalStateException("serial-1 broke")

        assertEquals(emptyMap(), useCase(TraceId("trace-1")))

        assertEquals(listOf("diary.pen_counters_read_failed"), logger.records.map { it.eventCode.value })
        assertTrue(!logger.records.single().toString().contains("serial-1"))
    }

    @Test
    fun cancellationIsRethrownAndNotLogged() = runTest {
        registry.failure = CancellationException("stop")

        assertFailsWith<CancellationException> { useCase(TraceId("trace-1")) }
        assertTrue(logger.records.isEmpty())
    }
}
