package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LogRecordTest {

    @Test
    fun keepsTheFixedRedactionSafeFieldsItWasBuiltWith() {
        val record = LogRecord(
            traceId = TraceId("id-1"),
            utcEpochMs = 1_700_000_000_000L,
            severity = Severity.ERROR,
            eventCode = LogEventCode("storage.write_failed"),
            errorType = "java.io.IOException",
            stackTrace = "java.io.IOException: [redacted]",
        )

        assertEquals(TraceId("id-1"), record.traceId)
        assertEquals(1_700_000_000_000L, record.utcEpochMs)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(LogEventCode("storage.write_failed"), record.eventCode)
        assertEquals("java.io.IOException", record.errorType)
        assertEquals("java.io.IOException: [redacted]", record.stackTrace)
    }

    @Test
    fun repeatCountDefaultsToOneWhenOmitted() {
        val record = LogRecord(
            traceId = TraceId("id-1"),
            utcEpochMs = 1_700_000_000_000L,
            severity = Severity.WARN,
            eventCode = LogEventCode("ble.connection_lost"),
            errorType = null,
            stackTrace = null,
        )

        assertEquals(1, record.repeatCount)
    }

    @Test
    fun repeatCountCanBeOverriddenForAggregatedRepeats() {
        assertEquals(42, record(repeatCount = 42).repeatCount)
    }

    @Test
    fun repeatCountRejectsNonPositiveValues() {
        assertFailsWith<IllegalArgumentException> { record(repeatCount = 0) }
        assertFailsWith<IllegalArgumentException> { record(repeatCount = -1) }
    }

    private fun record(repeatCount: Int): LogRecord = LogRecord(
        traceId = TraceId("id-1"),
        utcEpochMs = 1_700_000_000_000L,
        severity = Severity.ERROR,
        eventCode = LogEventCode("storage.write_failed"),
        errorType = "java.io.IOException",
        stackTrace = "java.io.IOException: [redacted]",
        repeatCount = repeatCount,
    )
}
