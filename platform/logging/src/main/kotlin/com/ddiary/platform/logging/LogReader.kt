package com.ddiary.platform.logging

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream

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
    fun readNewest(limit: Int): List<LoggedRecord> {
        flushPending()
        val records = ArrayList<LoggedRecord>()
        for (file in logFiles().asReversed()) {
            // A file pruned after the listing is simply gone, not a read failure.
            val lines = try {
                file.readLines(Charsets.UTF_8)
            } catch (_: FileNotFoundException) {
                continue
            }
            for (line in lines.asReversed()) {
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
        target.outputStream().use { out -> logFiles().forEach { file -> copyLines(file, out) } }
        return target
    }

    // The writer may be mid-append and a file may lack its last newline: end every file with one so lines never join.
    private fun copyLines(file: File, out: OutputStream) {
        val bytes = try {
            file.readBytes()
        } catch (_: FileNotFoundException) {
            return
        }
        out.write(bytes)
        if (bytes.isNotEmpty() && bytes.last() != NEWLINE_BYTE) out.write(NEWLINE_BYTE.toInt())
    }

    private fun logFiles(): List<File> =
        directory.listFiles { file -> FileLogStore.FILE_NAME.matches(file.name) }.orEmpty().sortedBy { it.name }

    internal companion object {
        private const val NEWLINE_BYTE = '\n'.code.toByte()

        /** For component sets built without a log directory, such as app tests. */
        val EMPTY = LogReader(File(""), {})
    }
}
