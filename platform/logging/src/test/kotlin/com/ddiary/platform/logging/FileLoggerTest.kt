package com.ddiary.platform.logging

import com.ddiary.common.Clock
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileLoggerTest {
    private val clock = FakeClock(DAY_ONE_NOON)
    private val directory: File = Files.createTempDirectory("ddiary-log").toFile()

    @AfterTest
    fun removeDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun writesTheV1TsvFieldsWithNullErrorPlaceholders() {
        withLogger { it.log(record()) }

        assertEquals(
            listOf("v1", TRACE_ID, "$DAY_ONE_NOON", "ERROR", DEFAULT_EVENT_CODE, "1", "-", "-"),
            singleLine().split("\t"),
        )
        assertEquals("ddiary-20261213-0001.log", logFiles().single().name)
    }

    @Test
    fun escapesAMultiLineRedactedTraceIntoOneRecord() {
        withLogger { it.log(record(error = RedactedError.from(TabbedFailure()))) }

        val fields = singleLine().split("\t")
        val content = logFiles().single().readText()
        assertEquals(8, fields.size)
        assertEquals(1, content.count { it == '\n' })
        assertFalse(content.contains('\r'))
        assertTrue(fields[7].contains("\\n"))
        assertTrue(fields[7].contains("\\t"))
        assertTrue(fields[7].contains("\\\\"))
        assertTrue(fields[7].contains("[redacted]"))
        assertFalse(fields[7].contains(SECRET_MESSAGE))
    }

    @Test
    fun capsTheEscapedTraceAtTheConfiguredLimit() {
        withLogger { it.log(record(error = RedactedError.from(ManyFramesFailure()))) }

        val trace = singleLine().split("\t")[7]
        assertEquals(FileLoggerConfig.DEFAULT_MAX_TRACE_CHARS + TRUNCATED_MARKER.length, trace.length)
    }

    @Test
    fun truncationBacksOffSplitEscapesAndSurrogates() {
        val cases = listOf("ab\\" to 3, "a\\nb" to 2, "a\uD83D\uDE00b" to 2)
        for ((escaped, limit) in cases) {
            val retained = LogLineFormat.truncated(escaped, limit).removeSuffix(TRUNCATED_MARKER)
            assertFalse(retained.endsWith("\\"))
        }
        assertEquals("ab$TRUNCATED_MARKER", LogLineFormat.truncated("ab\\", 3))
        assertEquals("a$TRUNCATED_MARKER", LogLineFormat.truncated("a\\nb", 2))
        assertEquals("a$TRUNCATED_MARKER", LogLineFormat.truncated("a\uD83D\uDE00b", 2))
    }

    @Test
    fun aggregatesRepeatsOfTheSameKeyWithinTheWindow() {
        withLogger {
            listOf(0L, 1_000L, 2_000L).forEach { offset ->
                it.log(record(utcEpochMs = DAY_ONE_NOON + offset))
            }
        }

        assertEquals("3", singleLine().split("\t")[5])
    }

    @Test
    fun startsANewRecordWhenTheAggregationWindowExpires() {
        withLogger {
            it.log(record())
            it.log(record(utcEpochMs = DAY_ONE_NOON + FileLoggerConfig.DEFAULT_AGGREGATION_WINDOW_MS))
        }

        assertEquals(listOf("1", "1"), logLines().map { line -> line.split("\t")[5] })
    }

    @Test
    fun flushesThePendingAggregateOnlyAfterTheWindowExpires() {
        val store = FileLogStore(directory, clock, FileLoggerConfig())
        store.append(record())
        clock.epochMs = DAY_ONE_NOON + FileLoggerConfig.DEFAULT_AGGREGATION_WINDOW_MS - 1
        store.flushExpired()
        assertTrue(logFiles().isEmpty())

        clock.epochMs = DAY_ONE_NOON + FileLoggerConfig.DEFAULT_AGGREGATION_WINDOW_MS
        store.flushExpired()
        assertEquals(1, logLines().size)
    }

    @Test
    fun keepsDistinctKeysInSeparateRecords() {
        withLogger {
            it.log(record())
            it.log(record(eventCode = "ui.manual_glucose_save_failed"))
            it.log(record(error = RedactedError.from(TabbedFailure())))
        }

        assertEquals(3, logLines().size)
    }

    @Test
    fun sumsCallerRepeatCountsForTheSameKey() {
        withLogger {
            it.log(record(repeatCount = 2))
            it.log(record(repeatCount = 3, utcEpochMs = DAY_ONE_NOON + 1_000L))
        }

        assertEquals("5", singleLine().split("\t")[5])
    }

    @Test
    fun closeFlushesThePendingAggregate() {
        val logger = FileLogger(directory, clock)
        logger.log(record())
        logger.close()

        assertEquals(1, logLines().size)
    }

    @Test
    fun flushBlockingMakesQueuedRecordsVisible() {
        val logger = FileLogger(directory, clock)
        try {
            logger.log(record())
            logger.flushBlocking()

            assertEquals(1, logLines().size)
        } finally {
            logger.close()
        }
    }

    @Test
    fun logAfterCloseIsANoOp() {
        val logger = FileLogger(directory, clock)
        logger.close()
        logger.log(record())
        logger.flushBlocking()

        assertTrue(logFiles().isEmpty())
    }

    @Test
    fun containsLogIoFailuresInsteadOfThrowing() {
        val blocker = File(directory, "blocker").apply { writeText("x") }
        val nested = File(blocker, "nested")
        val logger = FileLogger(nested, clock)
        try {
            logger.log(record())
            logger.flushBlocking()

            assertTrue(blocker.delete())
            assertTrue(nested.mkdirs())
            logger.log(record(eventCode = "ui.manual_glucose_save_failed"))
            logger.flushBlocking()

            val logs = nested.listFiles().orEmpty().filter { it.name.endsWith(".log") }
            val fields = logs.single().readLines().single().split("\t")
            assertEquals(8, fields.size)
            assertEquals("ui.manual_glucose_save_failed", fields[4])
        } finally {
            logger.close()
        }
    }

    @Test
    fun deletesFilesPastTheRetentionWindowAndKeepsNewerOnes() {
        val expired = File(directory, "ddiary-20261129-0001.log").apply { writeText("old") }
        val kept = File(directory, "ddiary-20261130-0001.log").apply { writeText("old") }
        withLogger { it.log(record()) }

        assertFalse(expired.exists())
        assertTrue(kept.exists())
    }

    @Test
    fun deletesOldestFilesUntilTheTotalSizeFits() {
        val days = listOf("20261208", "20261209", "20261210", "20261211")
        val files = days.map { day ->
            File(directory, "ddiary-$day-0001.log").apply { writeBytes(ByteArray(PRUNED_FILE_BYTES)) }
        }
        withLogger { it.log(record()) }

        assertFalse(files[0].exists())
        assertFalse(files[1].exists())
        assertTrue(files[2].exists())
        assertTrue(files[3].exists())
        assertTrue(logFiles().sumOf { it.length() } <= FileLoggerConfig.DEFAULT_MAX_TOTAL_BYTES)
    }

    @Test
    fun rotatesToASecondFileWhenTheCurrentFileWouldOverflow() {
        withLogger(FileLoggerConfig(maxFileBytes = 100, maxTraceChars = 50)) {
            repeat(ROTATION_RECORDS) { index -> it.log(record(eventCode = "ui.event_$index")) }
        }

        assertEquals(listOf(2, 2), logFiles().sortedBy { it.name }.map { file -> file.readLines().size })
    }

    @Test
    fun defaultsMatchTheApprovedAdapterLimits() {
        val config = FileLoggerConfig()

        assertEquals(60_000L, config.aggregationWindowMs)
        assertEquals(1_000L, config.flushIntervalMs)
        assertEquals(1_048_576L, config.maxFileBytes)
        assertEquals(5_242_880L, config.maxTotalBytes)
        assertEquals(14, config.retentionDays)
        assertEquals(65_536, config.maxTraceChars)
    }

    @Test
    fun rejectsATraceCapThatDoesNotFitInOneFile() {
        assertFailsWith<IllegalArgumentException> {
            FileLoggerConfig(maxFileBytes = 100, maxTraceChars = 100)
        }
    }

    private fun withLogger(config: FileLoggerConfig = FileLoggerConfig(), block: (FileLogger) -> Unit) {
        val logger = FileLogger(directory, clock, config)
        try {
            block(logger)
        } finally {
            logger.close()
        }
    }

    private fun logFiles(): List<File> = directory.listFiles()?.filter { it.name.endsWith(".log") }.orEmpty()

    private fun logLines(): List<String> =
        logFiles().sortedBy { it.name }.flatMap { file -> file.readLines() }

    private fun singleLine(): String = logLines().single()

    private fun record(
        eventCode: String = DEFAULT_EVENT_CODE,
        error: RedactedError? = null,
        utcEpochMs: Long = clock.epochMs,
        repeatCount: Int = 1,
    ): LogRecord = LogRecord(
        traceId = TraceId(TRACE_ID),
        utcEpochMs = utcEpochMs,
        severity = Severity.ERROR,
        eventCode = LogEventCode(eventCode),
        error = error,
        repeatCount = repeatCount,
    )

    internal class FakeClock(var epochMs: Long) : Clock {
        override fun nowUtcEpochMs(): Long = epochMs

        override fun currentUtcOffsetSeconds(): Int = 0
    }

    private class TabbedFailure : RuntimeException(SECRET_MESSAGE) {
        init {
            stackTrace = arrayOf(
                StackTraceElement("com.example.FailingOperation", "explode", "C:\\logs\\tab\tfile.kt", FRAME_LINE),
            )
        }
    }

    private class ManyFramesFailure : RuntimeException(SECRET_MESSAGE) {
        init {
            stackTrace = Array(MANY_FRAMES) { index ->
                StackTraceElement("com.example.FailingOperation", "frame$index", "FailingTest.kt", index)
            }
        }
    }

    private companion object {
        const val DAY_ONE_NOON = 1_797_163_200_000L
        const val TRACE_ID = "trace-1"
        const val DEFAULT_EVENT_CODE = "ui.manual_glucose_list_failed"
        const val TRUNCATED_MARKER = "[truncated]"
        const val SECRET_MESSAGE = "glucose 180 secret"
        const val FRAME_LINE = 7
        const val MANY_FRAMES = 2_000
        const val ROTATION_RECORDS = 4
        const val PRUNED_FILE_BYTES = 2 * 1024 * 1024
    }
}
