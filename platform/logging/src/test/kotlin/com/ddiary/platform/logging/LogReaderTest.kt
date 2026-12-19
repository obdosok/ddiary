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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogReaderTest {
    private val directory: File = Files.createTempDirectory("ddiary-reader").toFile()
    private var flushes = 0
    private val reader = LogReader(directory) { flushes++ }

    @AfterTest
    fun removeDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun roundTripsEveryFieldIncludingEscapesAndTheTruncatedMarker() {
        val trace = "line one\nline\ttwo\r\\n literal${LogLineFormat.TRUNCATED_MARKER}"
        val raw = "v1\ttrace-a-1\t$NOON\tWARN\tui.test_failed\t7\tcom.example.Odd\\tType\\\\\t" +
            "line one\\nline\\ttwo\\r\\\\n literal${LogLineFormat.TRUNCATED_MARKER}"
        writeFile("20261213-0001", raw)

        assertEquals(
            LoggedRecord("trace-a-1", NOON, Severity.WARN, "ui.test_failed", 7, "com.example.Odd\tType\\", trace),
            reader.readNewest(LIMIT).single(),
        )
    }

    @Test
    fun readsNullErrorPlaceholdersAsNoError() {
        writeFile("20261213-0001", LogLineFormat.format(record(), MAX_TRACE))

        assertNull(reader.readNewest(LIMIT).single().errorType)
    }

    @Test
    fun keepsTheMarkerOfATraceTruncatedOnWrite() {
        val error = RedactedError.from(IllegalStateException("boom"))
        writeFile("20261213-0001", LogLineFormat.format(record(error = error), maxTraceChars = 21))

        val read = reader.readNewest(LIMIT).single().stackTrace
        assertTrue(read!!.endsWith(LogLineFormat.TRUNCATED_MARKER), read)
    }

    @Test
    fun skipsMalformedLinesAndKeepsTheRest() {
        val good = LogLineFormat.format(record(), MAX_TRACE)
        writeFile(
            "20261213-0001",
            good,
            "garbage",
            "v2\ttrace-1\t1\tERROR\tui.x_y\t1\t-\t-",
            "v1\tBad Id\t1\tERROR\tui.x_y\t1\t-\t-",
            "v1\ttrace-1\tnope\tERROR\tui.x_y\t1\t-\t-",
            "v1\ttrace-1\t1\tLOUD\tui.x_y\t1\t-\t-",
            "v1\ttrace-1\t1\tERROR\tui.x_y\t0\t-\t-",
            "v1\ttrace-1\t1\tERROR\tui.x_y\t1\tType\tbad\\xescape",
            good,
        )

        assertEquals(2, reader.readNewest(LIMIT).size)
    }

    @Test
    fun returnsNewestFirstAcrossFilesAndHonoursTheLimit() {
        writeFile("20261212-0001", line("old-1", 1), line("old-2", 2))
        writeFile("20261213-0001", line("mid-1", 3))
        writeFile("20261213-0002", line("new-1", 4), line("new-2", 5))

        assertEquals(
            listOf("new-2", "new-1", "mid-1", "old-2", "old-1"),
            reader.readNewest(LIMIT).map { it.traceId },
        )
        assertEquals(listOf("new-2", "new-1", "mid-1"), reader.readNewest(3).map { it.traceId })
    }

    @Test
    fun ignoresFilesThatAreNotLogFiles() {
        writeFile("20261213-0001", line("kept", 1))
        File(directory, "notes.txt").writeText(line("stray", 2) + "\n")

        assertEquals(listOf("kept"), reader.readNewest(LIMIT).map { it.traceId })
    }

    @Test
    fun flushesThePendingRecordBeforeReading() {
        val clock = FakeClock(NOON)
        FileLogger(directory, clock).use { logger ->
            logger.log(record())
            val live = LogReader(directory, logger::flushBlocking)

            assertEquals(1, live.readNewest(LIMIT).size)
        }
    }

    @Test
    fun exportsEveryKeptLineOldestFirstAndReplacesThePreviousExport() {
        writeFile("20261213-0001", line("b-1", 2))
        writeFile("20261212-0001", line("a-1", 1))
        val exportDirectory = File(directory, "export")
        reader.export(exportDirectory, "ddiary-log-old.txt")

        val target = reader.export(exportDirectory, "ddiary-log-new.txt")

        assertEquals(listOf("ddiary-log-new.txt"), exportDirectory.list()!!.toList())
        assertEquals(listOf(line("a-1", 1), line("b-1", 2)), target.readLines())
        assertEquals(2, flushes)
    }

    @Test
    fun exportKeepsLinesSeparateWhenAFileLacksItsTrailingNewline() {
        File(directory, "ddiary-20261212-0001.log").writeText(line("a-1", 1))
        writeFile("20261213-0001", line("b-1", 2))

        val target = reader.export(File(directory, "export"), "out.txt")

        assertEquals(listOf(line("a-1", 1), line("b-1", 2)), target.readLines())
    }

    @Test
    fun aFileThatCannotBeOpenedIsSkippedNotAReadFailure() {
        writeFile("20261213-0001", line("kept", 1))
        // A directory named like a log file throws FileNotFoundException on open, as a file pruned after listing does.
        File(directory, "ddiary-20261212-0001.log").mkdir()

        assertEquals(listOf("kept"), reader.readNewest(LIMIT).map { it.traceId })
        assertEquals(listOf(line("kept", 1)), reader.export(File(directory, "export"), "out.txt").readLines())
    }

    private fun line(trace: String, epochMs: Long): String =
        LogLineFormat.format(record(traceId = trace, utcEpochMs = epochMs), MAX_TRACE)

    private fun writeFile(name: String, vararg lines: String) {
        File(directory, "ddiary-$name.log").writeText(lines.joinToString("\n", postfix = "\n"))
    }

    private fun record(
        traceId: String = "trace-1",
        utcEpochMs: Long = NOON,
        severity: Severity = Severity.ERROR,
        error: RedactedError? = null,
        repeatCount: Int = 1,
    ) = LogRecord(TraceId(traceId), utcEpochMs, severity, LogEventCode("ui.test_failed"), error, repeatCount)

    private companion object {
        const val NOON = 1_797_163_200_000L
        const val MAX_TRACE = 65_536
        const val LIMIT = 500
    }
}
