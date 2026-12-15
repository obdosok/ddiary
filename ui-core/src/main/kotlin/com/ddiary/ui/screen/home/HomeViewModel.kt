package com.ddiary.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.HomeRecord
import com.ddiary.diary.HomeReadModel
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of Home: reading header, stat tiles, and the three latest mixed records
 * (docs/specs/ui/0013-home-and-app-shell.md).
 */
class HomeViewModel(
    dependencies: HomeDependencies,
    private val time: ManualGlucoseTime,
    private val display: HomeDisplay,
) : ViewModel() {
    private val observeHome = dependencies.observeHome
    private val basalReminder = dependencies.basalReminder
    private val observeInsulinCatalog = dependencies.observeInsulinCatalog
    private val idGenerator = dependencies.idGenerator
    private val logger = dependencies.logger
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
            basalReminder = null,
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
                combine(
                    observeHome(refreshTicks),
                    basalReminder(refreshTicks),
                    observeInsulinCatalog(),
                ) { model, reminder, catalog -> Triple(model, reminder, catalog) }
                    .collect { (model, reminder, catalog) ->
                        val now = time.nowUtcEpochMs()
                        mutableState.update { current ->
                            current.copy(
                                isLoading = false,
                                latestReading = model.latestManualGlucose?.let { reading ->
                                    headerReading(reading, now)
                                },
                                tiles = tiles(model, now),
                                basalReminder = mapBasalReminder(reminder, catalog, now, display),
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

    private fun ageAt(eventMs: Long, nowMs: Long): HomeAge = ageBetweenUtcMs(eventMs, nowMs)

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
        const val FRACTIONAL_PLURAL_COUNT = 2
        val HOME_LOAD_FAILED = LogEventCode("ui.home_load_failed")
    }
}
