package com.ddiary.platform.logging

import com.ddiary.common.Clock
import com.ddiary.common.LogRecord
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * One lock guards the files and the pending aggregate, because the PR4.5b crash handler writes
 * synchronously through this same store (ADR 0008 Decision 10).
 */
internal class FileLogStore(
    private val directory: File,
    private val clock: Clock,
    private val config: FileLoggerConfig,
) {
    private var pending: LogRecord? = null
    private var activeFile: File? = null
    private var activeDate: LocalDate? = null

    @Synchronized
    @Throws(IOException::class)
    fun append(record: LogRecord) {
        val current = pending
        if (current != null) {
            if (keyOf(current) == keyOf(record) &&
                record.utcEpochMs - current.utcEpochMs < config.aggregationWindowMs
            ) {
                pending = current.copy(repeatCount = sumRepeatCounts(current.repeatCount, record.repeatCount))
                return
            }
            flush()
        }
        pending = record
    }

    @Synchronized
    @Throws(IOException::class)
    fun flush() {
        val current = pending ?: return
        pending = null
        appendLine(current)
    }

    @Synchronized
    @Throws(IOException::class)
    fun flushExpired() {
        val current = pending ?: return
        if (clock.nowUtcEpochMs() - current.utcEpochMs >= config.aggregationWindowMs) {
            flush()
        }
    }

    @Throws(IOException::class)
    private fun appendLine(record: LogRecord) {
        val line = LogLineFormat.format(record, config.maxTraceChars)
        val bytes = line.toByteArray(Charsets.UTF_8)
        val file = fileFor(bytes.size + NEWLINE_BYTES)
        FileOutputStream(file, true).use { stream ->
            stream.write(bytes)
            stream.write(NEWLINE)
        }
        prune()
    }

    @Throws(IOException::class)
    private fun fileFor(lineBytes: Int): File {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create the log directory $directory")
        }
        val today = Instant.ofEpochMilli(clock.nowUtcEpochMs()).atZone(ZoneOffset.UTC).toLocalDate()
        val current = activeFile?.takeIf { activeDate == today }
            ?: matchingFiles().filter { it.date == today }.maxByOrNull { it.sequence }?.file
            ?: namedFile(today, FIRST_SEQUENCE)
        val file = if (current.length() > 0 && current.length() + lineBytes > config.maxFileBytes) {
            namedFile(today, (parseFile(current)?.sequence ?: FIRST_SEQUENCE) + 1)
        } else {
            current
        }
        activeFile = file
        activeDate = today
        return file
    }

    private fun prune() {
        val active = activeFile
        val now = clock.nowUtcEpochMs()
        val retentionMs = config.retentionDays.toLong() * MILLIS_PER_DAY
        // File-date granularity: a file dated exactly 14 days back expires at its 00:00 UTC start (ADR 0008).
        matchingFiles()
            .filter { entry ->
                entry.file != active &&
                    entry.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + retentionMs <= now
            }
            .forEach { entry -> entry.file.delete() }
        var total = matchingFiles().sumOf { it.file.length() }
        for (entry in matchingFiles().filter { it.file != active }) {
            if (total <= config.maxTotalBytes) return
            val size = entry.file.length()
            if (entry.file.delete()) total -= size
        }
    }

    private fun matchingFiles(): List<LogFile> =
        directory.listFiles().orEmpty().mapNotNull { parseFile(it) }.sortedBy { it.file.name }

    private fun parseFile(file: File): LogFile? {
        val match = FILE_NAME.matchEntire(file.name) ?: return null
        val date = try {
            LocalDate.parse(match.groupValues[DATE_GROUP], DATE_FORMAT)
        } catch (_: DateTimeParseException) {
            null
        }
        return date?.let { LogFile(it, match.groupValues[SEQUENCE_GROUP].toInt(), file) }
    }

    private fun namedFile(date: LocalDate, sequence: Int): File =
        File(directory, "ddiary-${date.format(DATE_FORMAT)}-${sequence.toString().padStart(SEQUENCE_DIGITS, '0')}.log")

    private class LogFile(val date: LocalDate, val sequence: Int, val file: File)

    internal companion object {
        fun keyOf(record: LogRecord): AggregationKey =
            AggregationKey(record.eventCode.value, record.error?.typeName)

        fun sumRepeatCounts(first: Int, second: Int): Int =
            (first.toLong() + second).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        data class AggregationKey(val eventCode: String, val errorTypeName: String?)

        const val FIRST_SEQUENCE = 1
        const val DATE_GROUP = 1
        const val SEQUENCE_GROUP = 2
        const val SEQUENCE_DIGITS = 4
        const val NEWLINE_BYTES = 1
        const val MILLIS_PER_DAY = 86_400_000L
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
        /** Also the reader's filter, so both agree on which files are log files (T11.26). */
        val FILE_NAME = Regex("""ddiary-(\d{8})-(\d{4})\.log""")
        val NEWLINE = byteArrayOf('\n'.code.toByte())
    }
}
