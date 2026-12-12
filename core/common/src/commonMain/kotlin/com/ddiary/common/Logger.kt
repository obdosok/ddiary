package com.ddiary.common

/**
 * Raw logging is banned in production sources, so every log path goes through this port and the
 * ban keeps holding (ADR 0008 Decision 1).
 */
interface Logger {
    fun log(record: LogRecord)
}
