package com.ddiary.ui.screen.settings

import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/** UI state of the Error log screen (UI spec 0005 section 10); [traceFilter] overrides [filter] until cleared. */
data class ErrorLogUiState(
    val isLoading: Boolean = true,
    val readFailed: Boolean = false,
    val loaded: List<ErrorLogRow> = emptyList(),
    val filter: ErrorLogFilter = ErrorLogFilter.PROBLEMS,
    val traceFilter: TraceId? = null,
    val expandedIndex: Int? = null,
    val isExporting: Boolean = false,
    val exportFailed: Boolean = false,
) {
    val rows: List<ErrorLogRow>
        get() = loaded.filter { row ->
            when {
                traceFilter != null -> row.record.traceId == traceFilter
                filter == ErrorLogFilter.PROBLEMS -> row.record.severity >= Severity.WARN
                else -> true
            }
        }
}
