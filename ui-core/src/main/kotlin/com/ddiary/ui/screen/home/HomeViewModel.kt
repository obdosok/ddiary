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
import com.ddiary.diary.HomeRecord
import com.ddiary.diary.HomeReadModel
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of Home: reading header, stat tiles, and the three latest mixed records
 * (docs/specs/ui/0013-home-and-app-shell.md).
 */
class HomeViewModel(
    private val observeHome: ObserveHomeUseCase,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
    private val time: ManualGlucoseTime,
    private val display: HomeDisplay,
) : ViewModel() {
    private val refreshTicks = MutableStateFlow(0L)
    private val mutableState = MutableStateFlow(
        HomeUiState(
            isLoading = true,
            latestReading = null,
            tiles = HomeTilesUi(
                insulinDoseText = null,
                insulinAge = null,
                insulinLast24hText = null,
                insulinDosePluralCount = null,
                insulinLast24hPluralCount = null,
            ),
            latestRecords = emptyList(),
            loadError = false,
        ),
    )
    private var observationJob: Job? = null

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
                observeHome(refreshTicks).collect { model ->
                    val now = time.nowUtcEpochMs()
                    mutableState.update { current ->
                        current.copy(
                            isLoading = false,
                            latestReading = model.latestManualGlucose?.let { reading ->
                                headerReading(reading, now)
                            },
                            tiles = tiles(model, now),
                            latestRecords = model.latestRecords.map(::recordRow),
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

    /** Asks the read model to recompute ages and slide the 24-hour window from Clock. */
    fun onMinuteTick() {
        refreshTicks.value = refreshTicks.value + 1
    }

    private fun headerReading(reading: GlucoseReading, now: Long): HomeHeaderReading = HomeHeaderReading(
        valueText = display.glucose.formatter.formatValue(reading.value, display.glucose.unit),
        unitText = display.glucose.formatter.formatUnit(display.glucose.unit),
        age = ageAt(reading.eventTime.utcEpochMs, now),
        isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
    )

    private fun tiles(model: HomeReadModel, now: Long): HomeTilesUi = HomeTilesUi(
        insulinDoseText = model.lastInsulin?.let { display.insulinFormatter.formatDose(it.dose) },
        insulinAge = model.lastInsulin?.let { ageAt(it.eventTime.utcEpochMs, now) },
        insulinLast24hText = display.insulinFormatter.formatDose(model.insulinLast24h),
        insulinDosePluralCount = model.lastInsulin?.let { pluralCount(it.dose) },
        insulinLast24hPluralCount = pluralCount(model.insulinLast24h),
    )

    // Android plural selection takes an Int; fractional doses use the few/other copy (spec 0013).
    private fun pluralCount(units: InsulinUnits): Int {
        val value = units.units
        val whole = value.toInt()
        return if (value == whole.toDouble()) whole else FRACTIONAL_PLURAL_COUNT
    }

    private fun recordRow(record: HomeRecord): HomeRecordRow = when (record) {
        is HomeRecord.Glucose -> HomeRecordRow(
            id = record.reading.id,
            valueText = display.glucose.formatter.formatValue(record.reading.value, display.glucose.unit),
            unitText = display.glucose.formatter.formatUnit(display.glucose.unit),
            eventTimeText = display.glucose.formatter.formatEventTime(record.reading.eventTime),
            isOutOfRange = record.reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
            kind = TimelineRecordKind.GLUCOSE,
        )
        is HomeRecord.Insulin -> HomeRecordRow(
            id = record.record.id,
            valueText = display.insulinFormatter.formatDose(record.record.dose),
            unitText = display.insulinUnitLabel,
            eventTimeText = display.insulinFormatter.formatTime(record.record.eventTime),
            isOutOfRange = false,
            kind = if (record.record.category == InsulinCategory.BASAL) {
                TimelineRecordKind.INSULIN_BASAL
            } else {
                TimelineRecordKind.INSULIN_BOLUS
            },
        )
    }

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
        const val MINUTES_PER_HOUR = 60
        const val MINUTE_MS = 60_000L
        const val HALF_MINUTE_MS = 30_000L
        const val FRACTIONAL_PLURAL_COUNT = 2
        val HOME_LOAD_FAILED = LogEventCode("ui.home_load_failed")
    }
}
