package com.ddiary.ui.screen.settings

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.io.File

internal class FakeLogHistory(var records: List<LogRecord> = emptyList()) : LogHistory {
    var readFailure: Throwable? = null
    var exportFailure: Throwable? = null
    var reads = 0
    val exportedNames = mutableListOf<String>()

    override suspend fun readNewest(limit: Int): List<LogRecord> {
        reads++
        readFailure?.let { throw it }
        return records.take(limit)
    }

    override suspend fun export(fileName: String): File {
        exportedNames += fileName
        exportFailure?.let { throw it }
        return File(fileName)
    }
}

internal class ErrorLogHarness(records: List<LogRecord> = emptyList()) {
    val history = FakeLogHistory(records)
    val logger = FakeLogger()
    val clock = FakeClock(NOON_UTC)

    fun viewModel() = ErrorLogViewModel(history, FakeIdGenerator(), clock, logger, UtcOffsets)

    companion object {
        const val NOON_UTC = 1_797_163_200_000L
    }
}

internal fun logRecord(
    traceId: String = "trace-1",
    severity: Severity = Severity.ERROR,
    code: String = "ui.test_failed",
    error: RedactedError? = null,
    repeatCount: Int = 1,
) = LogRecord(TraceId(traceId), ErrorLogHarness.NOON_UTC, severity, LogEventCode(code), error, repeatCount)

internal object UtcOffsets : com.ddiary.common.LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
}
