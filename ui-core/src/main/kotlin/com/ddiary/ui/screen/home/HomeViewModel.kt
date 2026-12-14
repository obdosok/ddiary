package com.ddiary.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of Home: latest manual reading with its age and the three latest manual records
 * (docs/specs/ui/0013-home-and-app-shell.md). Stat tiles arrive with T04.17.
 */
class HomeViewModel(
    private val observeReadings: ObserveGlucoseReadingsUseCase,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
    private val time: ManualGlucoseTime,
    private val display: ManualGlucoseDisplay,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        HomeUiState(isLoading = true, latestReading = null, latestRecords = emptyList(), loadError = false),
    )
    private var observationJob: Job? = null
    private var latestReadingEventMs: Long? = null

    val state: StateFlow<HomeUiState> = mutableState.asStateFlow()

    init {
        onRetryLoad()
    }

    fun onRetryLoad() {
        observationJob?.cancel()
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update { it.copy(loadError = false) }
        observationJob = viewModelScope.launch {
            val failure = runCatching {
                observeReadings().collect { readings ->
                    val manual = readings
                        .filter { it.source == SourceId.MANUAL }
                        .sortedWith(
                            compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }
                                .thenByDescending { it.id },
                        )
                    val now = time.nowUtcEpochMs()
                    latestReadingEventMs = manual.firstOrNull()?.eventTime?.utcEpochMs
                    mutableState.update {
                        it.copy(
                            isLoading = false,
                            latestReading = manual.firstOrNull()?.let { reading ->
                                headerReading(reading, now)
                            },
                            latestRecords = manual.take(MAX_LATEST_RECORDS).map(::recordRow),
                            loadError = false,
                        )
                    }
                }
            }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                logLoadFailure(traceId, failure)
                mutableState.update { it.copy(loadError = true) }
            }
        }
    }

    /** Refreshes the displayed age; called at least once a minute while Home is visible. */
    fun onMinuteTick() {
        val eventMs = latestReadingEventMs ?: return
        val now = time.nowUtcEpochMs()
        mutableState.update { current ->
            val currentReading = current.latestReading ?: return@update current
            current.copy(latestReading = currentReading.copy(age = ageAt(eventMs, now)))
        }
    }

    private fun headerReading(reading: GlucoseReading, now: Long): HomeHeaderReading = HomeHeaderReading(
        valueText = display.formatter.formatValue(reading.value, display.unit),
        unitText = display.formatter.formatUnit(display.unit),
        age = ageAt(reading.eventTime.utcEpochMs, now),
        isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
    )

    private fun recordRow(reading: GlucoseReading): HomeRecordRow = HomeRecordRow(
        id = reading.id,
        valueText = display.formatter.formatValue(reading.value, display.unit),
        unitText = display.formatter.formatUnit(display.unit),
        eventTimeText = display.formatter.formatEventTime(reading.eventTime),
        isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
    )

    private fun ageAt(eventMs: Long, nowMs: Long): HomeAge {
        val elapsedMs = (nowMs - eventMs).coerceAtLeast(0L)
        val totalMinutes = ((elapsedMs + HALF_MINUTE_MS) / MINUTE_MS).toInt()
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        return when {
            hours == 0 -> HomeAge.Minutes(minutes)
            minutes == 0 -> HomeAge.Hours(hours)
            else -> HomeAge.HoursMinutes(hours, minutes)
        }
    }

    private fun logLoadFailure(traceId: TraceId, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = time.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = HOME_LOAD_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }

    private companion object {
        const val MAX_LATEST_RECORDS = 3
        const val MINUTES_PER_HOUR = 60
        const val MINUTE_MS = 60_000L
        const val HALF_MINUTE_MS = 30_000L
        val HOME_LOAD_FAILED = LogEventCode("ui.home_load_failed")
    }
}
