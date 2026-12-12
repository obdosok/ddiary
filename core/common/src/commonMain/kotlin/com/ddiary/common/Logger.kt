package com.ddiary.common

/**
 * The single port all logging goes through (ADR 0008 Decisions 1 and 3). Every call passes a
 * [LogRecord] that cannot be constructed without an explicit [TraceId]: ids are threaded as
 * plain parameters from entry points, never read from ambient context (Option A), and nothing
 * writes to stdout, stderr, or platform loggers directly.
 */
interface Logger {
    fun log(record: LogRecord)
}
