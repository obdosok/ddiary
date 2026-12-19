package com.ddiary.app.store

import android.content.Context
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.platform.logging.LogReader
import com.ddiary.platform.logging.LoggedRecord
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.settings.ErrorLogDependencies
import com.ddiary.ui.screen.settings.ErrorLogEntry
import com.ddiary.ui.screen.settings.LogHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val EXPORT_DIRECTORY = "log-export"

/** The Error log screen's collaborators: the file reader of `:platform:logging` behind the `:ui-core` port (T11.26). */
internal fun errorLogDependencies(
    context: Context,
    logging: LoggingComponents,
    offsetResolver: LocalOffsetResolver,
): ErrorLogDependencies =
    ErrorLogDependencies(
        history = ReaderLogHistory(logging.logReader, File(context.cacheDir, EXPORT_DIRECTORY)),
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
        offsetResolver = offsetResolver,
    )

/** Removes the last manual log export once on start, off the main thread (UI spec 0005 section 10). */
internal fun clearLogExport(context: Context, scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) { File(context.cacheDir, EXPORT_DIRECTORY).deleteRecursively() }
}

private class ReaderLogHistory(private val reader: LogReader, private val exportDirectory: File) : LogHistory {
    override suspend fun readNewest(limit: Int): List<ErrorLogEntry> =
        withContext(Dispatchers.IO) { reader.readNewest(limit).map { it.toEntry() } }

    override suspend fun export(fileName: String): File =
        withContext(Dispatchers.IO) { reader.export(exportDirectory, fileName) }
}

private fun LoggedRecord.toEntry() = ErrorLogEntry(
    traceId = traceId,
    utcEpochMs = utcEpochMs,
    severity = severity,
    eventCode = eventCode,
    repeatCount = repeatCount,
    errorType = errorType,
    stackTrace = stackTrace,
)
