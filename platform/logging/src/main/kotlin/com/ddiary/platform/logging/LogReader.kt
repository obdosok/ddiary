package com.ddiary.platform.logging

import com.ddiary.common.LogRecord
import java.io.File
import java.io.IOException

/**
 * Reads the kept `ddiary-*.log` files back for the Error log screen and writes the manual export
 * (UI spec 0005 section 10, T11.26). Both flush the logger's pending repeat record first so the newest
 * record is included; a read never changes the files.
 */
class LogReader internal constructor(
    private val directory: File,
    private val flushPending: () -> Unit,
) {
    /** The newest [limit] well-formed records, newest first by file and line order; a malformed line is skipped. */
    @Throws(IOException::class)
    fun readNewest(limit: Int): List<LogRecord> {
        flushPending()
        val records = ArrayList<LogRecord>()
        for (file in logFiles().asReversed()) {
            for (line in file.readLines(Charsets.UTF_8).asReversed()) {
                LogLineFormat.parse(line)?.let(records::add)
                if (records.size >= limit) return records
            }
        }
        return records
    }

    /** Writes every kept line, oldest first, to [fileName] in [exportDirectory], replacing any earlier export. */
    @Throws(IOException::class)
    fun export(exportDirectory: File, fileName: String): File {
        flushPending()
        exportDirectory.deleteRecursively()
        if (!exportDirectory.mkdirs()) throw IOException("Cannot create the export directory")
        val target = File(exportDirectory, fileName)
        target.outputStream().use { out -> logFiles().forEach { file -> file.inputStream().use { it.copyTo(out) } } }
        return target
    }

    private fun logFiles(): List<File> =
        directory.listFiles { file -> FileLogStore.FILE_NAME.matches(file.name) }.orEmpty().sortedBy { it.name }

    internal companion object {
        /** For component sets built without a log directory, such as app tests. */
        val EMPTY = LogReader(File(""), {})
    }
}
