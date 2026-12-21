package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger

/** Keeps every record the alert notifier and job log; the trace id and clock are fixed so tests can assert them. */
internal class RecordingAlertLog {
    val records = mutableListOf<LogRecord>()

    val failures = AlertFailureLog(
        logger = object : Logger {
            override fun log(record: LogRecord) {
                synchronized(records) { records += record }
            }
        },
        clock = object : Clock {
            override fun nowUtcEpochMs() = 1L

            override fun currentUtcOffsetSeconds() = 0
        },
        ids = object : IdGenerator {
            override fun nextId() = "trace-1"
        },
    )
}
