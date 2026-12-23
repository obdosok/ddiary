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
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val LOAD_FAILED_CODE = LogEventCode("ui.daily_balance_load_failed")

/** Loads the daily-balance ISF card apart from the period metrics (UI spec 0008 section 3). */
class DailyBalanceViewModel(
    private val port: DailyBalancePort,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DailyBalanceState())
    private var loading: Job? = null
    private var resumed = false

    val state: StateFlow<DailyBalanceState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun onResume() {
        if (resumed) load()
        resumed = true
    }

    fun onRetry() {
        if (mutableState.value.error) load()
    }

    private fun load() {
        loading?.cancel()
        mutableState.update { it.copy(loading = true, error = false) }
        loading = viewModelScope.launch {
            runCatching { port.load() }
                .onSuccess { model -> mutableState.value = DailyBalanceState(model, loading = false) }
                .onFailure { failure ->
                    if (failure is CancellationException || failure is Error) throw failure
                    logger.log(
                        LogRecord(
                            traceId = TraceId(idGenerator.nextId()),
                            utcEpochMs = clock.nowUtcEpochMs(),
                            severity = Severity.ERROR,
                            eventCode = LOAD_FAILED_CODE,
                            error = RedactedError.from(failure),
                        ),
                    )
                    mutableState.update { it.copy(loading = false, error = true) }
                }
        }
    }
}
