package com.ddiary.platform.logging

import android.content.Context
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import java.io.File

object Logging {
    fun create(context: Context, clock: Clock, idGenerator: IdGenerator): LoggingComponents {
        val logger = FileLogger(File(context.noBackupFilesDir, LOG_DIRECTORY), clock)
        val delegate = Thread.getDefaultUncaughtExceptionHandler()
        // The composition root owns the system ports and injects them; this adapter must never
        // construct a Clock or IdGenerator (journal D105, ADR 0007).
        Thread.setDefaultUncaughtExceptionHandler(CrashLoggingHandler(logger, clock, idGenerator, delegate))
        return LoggingComponents(logger, clock, idGenerator)
    }

    private const val LOG_DIRECTORY = "logs"
}
