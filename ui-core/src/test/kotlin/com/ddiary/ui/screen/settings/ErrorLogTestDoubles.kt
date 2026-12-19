package com.ddiary.ui.screen.settings

import com.ddiary.common.Severity
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.io.File

internal class FakeLogHistory(var records: List<ErrorLogEntry> = emptyList()) : LogHistory {
    var readFailure: Throwable? = null
    var exportFailure: Throwable? = null
    var reads = 0
    var readGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var exportGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val exportedNames = mutableListOf<String>()

    override suspend fun readNewest(limit: Int): List<ErrorLogEntry> {
        reads++
        readGate?.await()
        readFailure?.let { throw it }
        return records.take(limit)
    }

    override suspend fun export(fileName: String): File {
        exportedNames += fileName
        exportGate?.await()
        exportFailure?.let { throw it }
        return File(fileName)
    }
}

internal class ErrorLogHarness(records: List<ErrorLogEntry> = emptyList()) {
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
    errorType: String? = null,
    repeatCount: Int = 1,
) = ErrorLogEntry(
    traceId, ErrorLogHarness.NOON_UTC, severity, code, repeatCount, errorType,
    stackTrace = errorType?.let { "frame one\nframe two" },
)

internal object UtcOffsets : com.ddiary.common.LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
}
