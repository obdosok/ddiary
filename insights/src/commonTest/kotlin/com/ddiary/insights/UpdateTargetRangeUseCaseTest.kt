package com.ddiary.insights

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

class UpdateTargetRangeUseCaseTest {
    private val store = FakeLevelBSettingsStore()
    private val clock = FixedClock(epochMs = 1_000L)
    private val logger = FakeLogger()
    private val useCase = UpdateTargetRangeUseCase(store, clock, logger)
    private val traceId = TraceId("trace-1")
    private val range = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))

    @Test
    fun savesTheRange() = runTest {
        val result = useCase(range, traceId)

        assertEquals(UpdateTargetRangeResult.Saved, result)
        assertEquals(listOf(range), store.saved)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storageFailureReturnsFailedAndLogsOnceWithoutValues() = runTest {
        val cause = IllegalStateException("failed to save 80 to 160")
        store.failure = cause

        val result = useCase(range, traceId)

        assertEquals(UpdateTargetRangeResult.StorageFailed, result)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(clock.nowUtcEpochMs(), record.utcEpochMs)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("insights.target_range_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        val rendered = record.toString()
        assertFalse(rendered.contains("failed to save"), rendered)
        assertFalse(rendered.contains("80"), rendered)
        assertFalse(rendered.contains("160"), rendered)
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun cancellationIsRethrownWithoutLogging() = runTest {
        val cancellation = CancellationException("cancelled")
        store.failure = cancellation

        val thrown = assertFailsWith<CancellationException> { useCase(range, traceId) }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun fatalErrorIsRethrownWithoutLogging() = runTest {
        val fatal = Error("fatal")
        store.failure = fatal

        val thrown = assertFailsWith<Error> { useCase(range, traceId) }

        assertSame(fatal, thrown)
        assertTrue(logger.records.isEmpty())
    }
}
