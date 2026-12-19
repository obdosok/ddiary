package com.ddiary.ui.screen.settings

import com.ddiary.common.Severity

/** One record of the app's own log as the Error log screen shows it: plain read-only text, never fed to the logger. */
data class ErrorLogEntry(
    val traceId: String,
    val utcEpochMs: Long,
    val severity: Severity,
    val eventCode: String,
    val repeatCount: Int,
    val errorType: String?,
    val stackTrace: String?,
)
