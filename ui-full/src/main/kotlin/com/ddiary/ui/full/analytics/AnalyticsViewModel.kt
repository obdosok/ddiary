package com.ddiary.ui.full.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.insights.AnalyticsPeriod
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val LOAD_FAILED_CODE = LogEventCode("ui.analytics_load_failed")
private val PERIOD_SAVE_FAILED_CODE = LogEventCode("ui.analytics_period_save_failed")

/**
 * Collects the period metrics for the Analytics screen and keeps the last result on screen while
 * a newer one is pending or a read fails (UI spec 0008 section 3). Failures are logged once,
 * without any health data.
 */
class AnalyticsViewModel(
    private val source: AnalyticsSource,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AnalyticsUiState())
    private var collecting: Job? = null
    private var resumed = false

    val state: StateFlow<AnalyticsUiState> = mutableState.asStateFlow()

    init {
        startCollecting()
    }

    fun onResume() {
        if (!resumed) {
            resumed = true
            return
        }
        source.refresh()
    }

    fun onRetry() {
        if (!mutableState.value.error) return
        mutableState.update { it.copy(error = false) }
        startCollecting()
    }

    fun onPeriodSelected(period: AnalyticsPeriod) {
        if (period == mutableState.value.selectedPeriod) return
        mutableState.update { it.copy(tappedPeriod = period) }
        viewModelScope.launch {
            val failure = runCatching { source.selectPeriod(period) }.exceptionOrNull() ?: return@launch
            rethrowIfFatal(failure)
            logFailure(PERIOD_SAVE_FAILED_CODE, failure)
            mutableState.update { if (it.tappedPeriod == period) it.copy(tappedPeriod = null) else it }
        }
    }

    private fun startCollecting() {
        collecting?.cancel()
        collecting = viewModelScope.launch {
            val failure = runCatching { collectSource() }.exceptionOrNull() ?: return@launch
            rethrowIfFatal(failure)
            logFailure(LOAD_FAILED_CODE, failure)
            mutableState.update { it.copy(error = true) }
        }
    }

    private suspend fun collectSource() {
        source.metrics().collect { metrics ->
            mutableState.update { current ->
                current.copy(
                    metrics = metrics,
                    tappedPeriod = current.tappedPeriod?.takeIf { it != metrics.period },
                    error = false,
                )
            }
        }
    }

    private fun rethrowIfFatal(failure: Throwable) {
        if (failure is CancellationException || failure is Error) throw failure
    }

    private fun logFailure(code: LogEventCode, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = code,
                error = RedactedError.from(failure),
            ),
        )
    }
}
