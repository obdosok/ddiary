package com.ddiary.ui.screen.settings

import com.ddiary.common.LogRecord
import java.io.File

/** The app's own error log as the Error log screen sees it; each app adapts `:platform:logging` to it (T11.26). */
interface LogHistory {
    /** The newest [limit] records, newest first, after the logger's pending repeat record is flushed. */
    suspend fun readNewest(limit: Int): List<LogRecord>

    /** Writes the kept log lines, oldest first, as one file named [fileName] and returns it. */
    suspend fun export(fileName: String): File
}
