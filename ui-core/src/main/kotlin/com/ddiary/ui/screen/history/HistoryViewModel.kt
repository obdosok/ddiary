package com.ddiary.ui.screen.history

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
import com.ddiary.diary.HistoryDay
import com.ddiary.diary.HistoryFeed
import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.HistorySearchTerms
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.format.formatTemplate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of History: 7-day paging, day headers, and row content
 * (docs/specs/ui/0004-history-and-edit.md).
 */
class HistoryViewModel(
    private val observeHistory: ObserveHistoryUseCase,
    private val observations: HistoryObservations,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
    private val clock: Clock,
    private val display: HistoryDisplay,
) : ViewModel() {
    private val loadedPages = MutableStateFlow(1)
    private val searchQuery = MutableStateFlow("")
    private val showAirShots = MutableStateFlow(false)
    private var pagingFromVisibleCount: Int? = null
    private val mutableState = MutableStateFlow(HistoryUiState())
    private var observationJob: Job? = null

    val state: StateFlow<HistoryUiState> = mutableState.asStateFlow()

    val photoThumbnails get() = display.photoThumbnails

    init {
        onRetryLoad()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun onRetryLoad() {
        observationJob?.cancel()
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update { current ->
            current.copy(
                isLoading = current.days.isEmpty(),
                isLoadingEarlier = false,
                loadError = false,
            )
        }
        observationJob = viewModelScope.launch {
            val failure = runCatching {
                val sites = observations.injectionSites(includeHidden = true)
                val searchFeeds = combine(searchQuery, sites) { raw, currentSites ->
                    raw to currentSites
                }.flatMapLatest { (raw, currentSites) ->
                    val query = raw.trim()
                    if (query.isEmpty()) {
                        flowOf(null)
                    } else {
                        observeHistory.search(query, historySearchTerms(display, currentSites))
                    }
                }
                combine(
                    combine(observeHistory.observe(loadedPages), searchFeeds, showAirShots) { base, search, show ->
                        Triple(base, search, show)
                    },
                    observations.insulinCatalog(),
                    sites,
                ) { (base, search, show), catalog, currentSites ->
                    HistoryLoad(base, search, catalog, currentSites, show)
                }
                    .collect(::applyLoad)
            }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                logLoadFailure(traceId, failure)
                mutableState.update { current ->
                    current.copy(
                        isLoading = false,
                        isLoadingEarlier = false,
                        loadError = true,
                    )
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        if (mutableState.value.searchQuery == query) return
        mutableState.update { it.copy(searchQuery = query) }
        searchQuery.value = query
        onRetryLoad()
    }

    private fun applyLoad(loaded: HistoryLoad) {
        val feed = loaded.search ?: loaded.base
        val shown = withoutHiddenAirShots(feed, loaded.showAirShots)
        val hasMore = loaded.search == null && loaded.base.hasMore
        // A page of hidden air shots only must not end the paging or look like an empty history.
        val advance = hasMore && (shown.isEmpty() || isStalledPage(shown, pagingFromVisibleCount))
        if (advance) loadedPages.update { it + 1 } else pagingFromVisibleCount = null
        mutableState.update { current ->
            current.copy(
                isLoading = advance && shown.isEmpty(),
                days = mapFeed(shown, loaded.catalog, loaded.sites),
                hasMore = hasMore,
                isLoadingEarlier = advance && shown.isNotEmpty(),
                loadError = false,
                hasAirShots = loaded.base.hasAirShots() || loaded.search?.hasAirShots() == true,
                showAirShots = loaded.showAirShots,
            )
        }
    }

    fun onShowAirShotsChanged(show: Boolean) {
        showAirShots.value = show
    }

    fun onLoadEarlier() {
        val current = mutableState.value
        if (current.loadError || current.isLoading || current.isLoadingEarlier) return
        if (current.searchQuery.isNotBlank() || !current.hasMore) return
        mutableState.update { it.copy(isLoadingEarlier = true) }
        pagingFromVisibleCount = current.days.sumOf { it.rows.size }
        loadedPages.update { it + 1 }
    }

    private fun mapFeed(
        days: List<HistoryDay>,
        catalog: List<InsulinCatalogEntry>,
        sites: List<InjectionSiteOption>,
    ): List<HistoryDayUi> {
        val insulinNames = catalog.associate { it.id to it.name }
        val siteNames = sites.filterNot { it.isBuiltIn }.associate { it.site to it.name.orEmpty() }
        val today = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds()).localEpochDay
        return days.map { day -> mapDay(day, insulinNames, siteNames, today) }
    }

    private fun mapDay(
        day: HistoryDay,
        insulinNames: Map<String, String>,
        siteNames: Map<InjectionSite, String>,
        todayLocalEpochDay: Long,
    ): HistoryDayUi = HistoryDayUi(
        localEpochDay = day.localEpochDay,
        title = when (day.localEpochDay) {
            todayLocalEpochDay -> HistoryDayTitle.Today
            todayLocalEpochDay - 1 -> HistoryDayTitle.Yesterday
            else -> HistoryDayTitle.Date(display.dayFormatter.formatDay(day.localEpochDay))
        },
        rows = day.records.map { record ->
            when (record) {
                is HistoryRecord.Glucose -> mapGlucose(record)
                is HistoryRecord.Insulin -> mapInsulin(record, insulinNames, siteNames)
                is HistoryRecord.Meal -> mapMealRow(record, display)
                is HistoryRecord.Activity -> mapActivityRow(record, display)
            }
        },
    )

    private fun mapGlucose(record: HistoryRecord.Glucose): HistoryRowUi {
        val reading = record.reading
        return HistoryRowUi(
            id = reading.id,
            kind = TimelineRecordKind.GLUCOSE,
            title = display.glucose.formatter.format(reading.value, display.glucose.unit),
            subtitle = display.fingerstick,
            eventTimeText = display.insulinFormatter.formatTime(reading.eventTime),
            isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
        )
    }

    private fun mapInsulin(
        record: HistoryRecord.Insulin,
        insulinNames: Map<String, String>,
        siteNames: Map<InjectionSite, String>,
    ): HistoryRowUi {
        val dose = record.record
        val doseWithUnit = formatTemplate(
            display.insulinUnitTemplate,
            display.insulinFormatter.formatDose(dose.dose),
        )
        val titleTemplate = when (dose.category) {
            InsulinCategory.BASAL -> display.rowBasalTemplate
            InsulinCategory.BOLUS -> display.rowBolusTemplate
        }
        val subtitleParts = buildList {
            add(insulinNames[dose.insulinId] ?: dose.insulinId)
            add(siteText(display, dose.injectionSite, dose.injectionSide, siteNames))
            sourceLabel(dose.source, display)?.let(::add)
            if (dose.isAirShot) add(display.airShot)
        }
        return HistoryRowUi(
            id = dose.id,
            kind = if (dose.category == InsulinCategory.BASAL) {
                TimelineRecordKind.INSULIN_BASAL
            } else {
                TimelineRecordKind.INSULIN_BOLUS
            },
            title = formatTemplate(titleTemplate, doseWithUnit),
            subtitle = subtitleParts.joinToString(display.subtitleSeparator),
            eventTimeText = display.insulinFormatter.formatTime(dose.eventTime),
            isOutOfRange = false,
        )
    }

    private fun logLoadFailure(traceId: TraceId, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = HISTORY_LOAD_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }

    private companion object {
        val HISTORY_LOAD_FAILED = LogEventCode("ui.history_load_failed")
    }
}

private fun siteText(
    display: HistoryDisplay,
    site: InjectionSite?,
    side: InjectionSide?,
    siteNames: Map<InjectionSite, String>,
): String {
    val siteName = when (site) {
        null -> display.siteNotSet
        InjectionSite.ABDOMEN -> display.siteAbdomen
        InjectionSite.ARM -> display.siteArm
        InjectionSite.THIGH -> display.siteThigh
        else -> siteNames[site] ?: site.value
    }
    val sideName = when (side) {
        null -> null
        InjectionSide.LEFT -> display.sideLeft
        InjectionSide.RIGHT -> display.sideRight
    }
    return if (site == null || sideName == null) {
        siteName
    } else {
        formatTemplate(display.siteSideTemplate, siteName, sideName)
    }
}

private fun sourceLabel(source: SourceId, display: HistoryDisplay): String? = when (source) {
    SourceId.NFC_PEN -> display.sourceNfc
    SourceId.LOCAL_COMPANION -> display.sourceCompanion
    else -> null
}

private fun isStalledPage(shown: List<HistoryDay>, visibleBefore: Int?): Boolean =
    visibleBefore?.let { before -> shown.sumOf { it.records.size } <= before } == true

private data class HistoryLoad(
    val base: HistoryFeed,
    val search: HistoryFeed?,
    val catalog: List<InsulinCatalogEntry>,
    val sites: List<InjectionSiteOption>,
    val showAirShots: Boolean,
)

private fun HistoryFeed.hasAirShots(): Boolean = days.any { day ->
    day.records.any { it is HistoryRecord.Insulin && it.record.isAirShot }
}

/** Display only: the feed itself, and everything the chart and the calculations read, keeps its air shots. */
private fun withoutHiddenAirShots(feed: HistoryFeed, show: Boolean): List<HistoryDay> =
    if (show) {
        feed.days
    } else {
        feed.days.mapNotNull { day ->
            val kept = day.records.filterNot { it is HistoryRecord.Insulin && it.record.isAirShot }
            if (kept.isEmpty()) null else day.copy(records = kept)
        }
    }

private fun historySearchTerms(
    display: HistoryDisplay,
    sites: List<InjectionSiteOption>,
): HistorySearchTerms = HistorySearchTerms(
    bolus = display.searchTypeBolus,
    basal = display.searchTypeBasal,
    insulin = display.searchTypeInsulin,
    glucose = display.searchTypeGlucose,
    fingerstick = display.searchTypeFingerstick,
    meal = display.searchTypeMeal,
    siteLabels = buildMap {
        put(InjectionSite.ABDOMEN, display.siteAbdomen)
        put(InjectionSite.ARM, display.siteArm)
        put(InjectionSite.THIGH, display.siteThigh)
        for (option in sites) {
            if (!option.isBuiltIn) {
                option.name?.let { name -> put(option.site, name) }
            }
        }
    },
)
