package com.ddiary.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.HomeRecord
import com.ddiary.diary.HomeReadModel
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.format.formatTemplate
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of Home: reading header, stat tiles, and the three latest mixed records
 * (docs/specs/ui/0013-home-and-app-shell.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    dependencies: HomeDependencies,
    private val time: ManualGlucoseTime,
    private val display: HomeDisplay,
    minuteTicks: Flow<Unit> = emptyFlow(),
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
        viewModelScope.launch {
            mutableState.subscriptionCount
                .map { subscribers -> subscribers > 0 }
                .distinctUntilChanged()
                .collectLatest { collected ->
                    if (collected) {
                        minuteTicks.collect { onMinuteTick() }
                    }
                }
        }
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
                                latestReading = model.latestGlucose?.let { reading ->
                                    mapHeaderReading(reading, now, display)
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

    private fun tiles(model: HomeReadModel, now: Long): HomeTilesUi = HomeTilesUi(
        insulinDoseText = model.lastInsulin?.let { display.insulinFormatter.formatDose(it.dose) },
        insulinAge = model.lastInsulin?.let { ageAt(it.eventTime.utcEpochMs, now) },
        insulinLast24hText = display.insulinFormatter.formatDose(model.insulinLast24h),
        insulinDosePluralCount = model.lastInsulin?.let { insulinPluralCount(it.dose) },
        insulinLast24hPluralCount = insulinPluralCount(model.insulinLast24h),
    )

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
        is HomeRecord.Meal -> {
            val meal = record.meal
            val valueText = meal.meal.carbsGrams?.let { carbs ->
                formatTemplate(display.rowMealCarbsTemplate, display.gramsFormatter.format(carbs))
            } ?: display.rowCarbsNotSet
            val subtitleParts = buildList {
                add(meal.meal.text)
                if (meal.meal.isImported) add(display.sourceCompanion)
            }
            HomeRecordRow(
                id = meal.id,
                valueText = valueText,
                unitText = null,
                eventTimeText = display.insulinFormatter.formatTime(meal.eventTime),
                isOutOfRange = false,
                kind = TimelineRecordKind.MEAL,
                subtitleText = subtitleParts.joinToString(display.subtitleSeparator),
                editable = false,
            )
        }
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
        val HOME_LOAD_FAILED = LogEventCode("ui.home_load_failed")
    }
}
