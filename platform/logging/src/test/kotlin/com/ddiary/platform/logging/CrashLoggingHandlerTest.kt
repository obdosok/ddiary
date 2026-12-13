package com.ddiary.platform.logging

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashLoggingHandlerTest {
    private val clock = FakeClock(DAY_ONE_NOON)
    private val idGenerator = FakeIdGenerator()
    private val directory: File = Files.createTempDirectory("ddiary-crash").toFile()

    @AfterTest
    fun removeDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun writesTheRedactedCrashRecordBeforeDelegating() {
        val logger = FileLogger(directory, clock)
        var delegated = 0
        var delegatedThread: Thread? = null
        var delegatedThrowable: Throwable? = null
        var observedLine: String? = null
        val delegate = Thread.UncaughtExceptionHandler { thread, throwable ->
            delegated++
            delegatedThread = thread
            delegatedThrowable = throwable
            observedLine = logLines().single()
        }
        val handler = CrashLoggingHandler(logger, clock, idGenerator, delegate)
        val failure = IllegalStateException(SECRET_MESSAGE)
        try {
            handler.uncaughtException(Thread.currentThread(), failure)
        } finally {
            logger.close()
        }

        assertEquals(1, delegated)
        assertEquals(Thread.currentThread(), delegatedThread)
        assertEquals(failure, delegatedThrowable)
        assertEquals(8, observedLine.orEmpty().split("\t").size)
        assertEquals(CRASH_EVENT_CODE, observedLine.orEmpty().split("\t")[4])
        assertEquals(TRACE_ID, observedLine.orEmpty().split("\t")[1])
        assertTrue(observedLine.orEmpty().contains("[redacted]"))
        assertFalse(observedLine.orEmpty().contains(SECRET_MESSAGE))
    }

    @Test
    fun stillDelegatesWhenTheLogDirectoryIsNotWritable() {
        val blocker = File(directory, "blocker").apply { writeText("x") }
        val logger = FileLogger(File(blocker, "logs"), clock)
        var delegated = 0
        val delegate = Thread.UncaughtExceptionHandler { _, _ -> delegated++ }
        val handler = CrashLoggingHandler(logger, clock, idGenerator, delegate)
        try {
            handler.uncaughtException(Thread.currentThread(), IllegalStateException(SECRET_MESSAGE))
        } finally {
            logger.close()
        }

        assertEquals(1, delegated)
    }

    @Test
    fun crashWriteAndQueuedRecordShareTheStoreLock() {
        val logger = FileLogger(directory, clock)
        try {
            logger.log(normalRecord())
            logger.awaitWriterIdle()
            assertTrue(logLines().isEmpty())

            logger.logCrash(crashRecord())

            val fields = logLines().map { line -> line.split("\t") }
            assertEquals(2, fields.size)
            fields.forEach { fieldsOfLine -> assertEquals(8, fieldsOfLine.size) }
            assertEquals(NORMAL_EVENT_CODE, fields.first()[4])
            assertEquals(CRASH_EVENT_CODE, fields.last()[4])
        } finally {
            logger.close()
        }
    }

    @Test
    fun drainsQueuedRecordsBeforeTheCrashRecordAfterUncaughtException() {
        val logger = FileLogger(directory, clock, FileLoggerConfig(), startWriter = false)
        val delegate = Thread.UncaughtExceptionHandler { _, _ -> }
        val handler = CrashLoggingHandler(logger, clock, idGenerator, delegate)
        try {
            logger.log(queuedRecord(FIRST_QUEUED_TRACE_ID, FIRST_QUEUED_EVENT_CODE))
            logger.log(queuedRecord(SECOND_QUEUED_TRACE_ID, SECOND_QUEUED_EVENT_CODE))
            handler.uncaughtException(Thread.currentThread(), IllegalStateException(SECRET_MESSAGE))
        } finally {
            logger.close()
        }

        val fields = logLines().map { line -> line.split("\t") }
        assertEquals(3, fields.size)
        fields.forEach { fieldsOfLine -> assertEquals(8, fieldsOfLine.size) }
        assertEquals(FIRST_QUEUED_EVENT_CODE, fields[0][4])
        assertEquals(SECOND_QUEUED_EVENT_CODE, fields[1][4])
        assertEquals(CRASH_EVENT_CODE, fields[2][4])
    }

    private fun normalRecord(): LogRecord = LogRecord(
        traceId = TraceId(NORMAL_TRACE_ID),
        utcEpochMs = DAY_ONE_NOON,
        severity = Severity.ERROR,
        eventCode = LogEventCode(NORMAL_EVENT_CODE),
        error = null,
    )

    private fun queuedRecord(traceId: String, eventCode: String): LogRecord = LogRecord(
        traceId = TraceId(traceId),
        utcEpochMs = DAY_ONE_NOON,
        severity = Severity.ERROR,
        eventCode = LogEventCode(eventCode),
        error = null,
    )

    private fun crashRecord(): LogRecord = LogRecord(
        traceId = TraceId(CRASH_TRACE_ID),
        utcEpochMs = DAY_ONE_NOON,
        severity = Severity.ERROR,
        eventCode = LogEventCode(CRASH_EVENT_CODE),
        error = RedactedError.from(IllegalStateException(SECRET_MESSAGE)),
    )

    private fun logLines(): List<String> =
        directory.listFiles().orEmpty()
            .filter { it.name.endsWith(".log") }
            .sortedBy { it.name }
            .flatMap { it.readLines() }

    private companion object {
        const val DAY_ONE_NOON = 1_797_163_200_000L
        const val TRACE_ID = "trace-1"
        const val NORMAL_TRACE_ID = "trace-normal"
        const val CRASH_TRACE_ID = "trace-crash"
        const val NORMAL_EVENT_CODE = "ui.manual_glucose_list_failed"
        const val CRASH_EVENT_CODE = "app.uncaught_crash"
        const val FIRST_QUEUED_TRACE_ID = "trace-queued-1"
        const val SECOND_QUEUED_TRACE_ID = "trace-queued-2"
        const val FIRST_QUEUED_EVENT_CODE = "ui.manual_glucose_list_failed"
        const val SECOND_QUEUED_EVENT_CODE = "ui.manual_glucose_save_failed"
        const val SECRET_MESSAGE = "glucose 180 secret"
    }
}
