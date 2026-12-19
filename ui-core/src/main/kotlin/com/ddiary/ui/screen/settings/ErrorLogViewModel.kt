package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the Error log screen (UI spec 0005 section 10): reads the newest records, filters them, and
 * exports the kept log only on the user's tap. A failure logs one event code with a redacted error.
 */
class ErrorLogViewModel(
    private val history: LogHistory,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
    private val offsetResolver: LocalOffsetResolver,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ErrorLogUiState())
    // No replay and no buffer without a collector: an effect is delivered to a live screen or dropped.
    private val mutableEffects = MutableSharedFlow<ErrorLogUiEffect>(extraBufferCapacity = 1)
    private var loadJob: Job? = null

    val state: StateFlow<ErrorLogUiState> = mutableState.asStateFlow()
    val effects: Flow<ErrorLogUiEffect> = mutableEffects

    /** Called each time the screen enters composition: the log is read on open, never at app start. */
    fun onScreenOpened() = load()

    fun onRetryLoad() = load()

    // One read at a time: a second request while one runs is ignored, so a failure is logged at most once.
    private fun load() {
        if (loadJob?.isActive == true) return
        mutableState.update { it.copy(isLoading = true, readFailed = false) }
        loadJob = viewModelScope.launch {
            val traceId = TraceId(idGenerator.nextId())
            val result = runCatching { history.readNewest(RECORD_LIMIT) }
            val failure = result.exceptionOrNull()
            rethrowFatal(failure)
            if (failure != null) logFailure(traceId, LOG_READ_FAILED, failure)
            val rows = result.getOrDefault(emptyList()).mapIndexed { index, record ->
                ErrorLogRow(index, record, offsetResolver.offsetSecondsAt(record.utcEpochMs))
            }
            mutableState.update {
                it.copy(isLoading = false, readFailed = failure != null, loaded = rows)
            }
        }
    }

    fun onFilterSelected(filter: ErrorLogFilter) =
        mutableState.update { it.copy(filter = filter, expandedIndex = null) }

    fun onRowClicked(index: Int) =
        mutableState.update { it.copy(expandedIndex = if (it.expandedIndex == index) null else index) }

    fun onShowTraceClicked(traceId: String) =
        mutableState.update { it.copy(traceFilter = traceId, expandedIndex = null) }

    fun onTraceFilterCleared() = mutableState.update { it.copy(traceFilter = null, expandedIndex = null) }

    fun onShareClicked() {
        if (state.value.isExporting) return
        mutableState.update { it.copy(isExporting = true, exportFailed = false) }
        viewModelScope.launch {
            val traceId = TraceId(idGenerator.nextId())
            val result = runCatching { history.export(exportFileName(clock)) }
            val failure = result.exceptionOrNull()
            rethrowFatal(failure)
            if (failure != null) logFailure(traceId, LOG_EXPORT_FAILED, failure)
            mutableState.update { it.copy(isExporting = false, exportFailed = failure != null) }
            result.getOrNull()?.let { mutableEffects.tryEmit(ErrorLogUiEffect.Share(it)) }
        }
    }

    /** The system could not open the share sheet for the exported file: same message and event as a failed export. */
    fun onShareLaunchFailed(failure: Throwable) {
        logFailure(TraceId(idGenerator.nextId()), LOG_EXPORT_FAILED, failure)
        mutableState.update { it.copy(exportFailed = true) }
    }

    private fun logFailure(traceId: TraceId, eventCode: LogEventCode, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = eventCode,
                error = RedactedError.from(failure),
            ),
        )
    }

    companion object {
        const val RECORD_LIMIT = 500
        private val LOG_READ_FAILED = LogEventCode("ui.log_read_failed")
        private val LOG_EXPORT_FAILED = LogEventCode("ui.log_export_failed")
    }
}

private val FILE_STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

private fun exportFileName(clock: Clock): String {
    val local = Instant.ofEpochMilli(clock.nowUtcEpochMs())
        .atOffset(ZoneOffset.ofTotalSeconds(clock.currentUtcOffsetSeconds()))
    return "ddiary-log-${local.format(FILE_STAMP)}.txt"
}

private fun rethrowFatal(failure: Throwable?) {
    if (failure is CancellationException || failure is Error) throw failure
}
