package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.SourceId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Observes History paged by 7 local days from [Clock]: page 1 is the last 7 days, and each
 * increment of [observe]'s page flow adds the previous 7 days until nothing is older
 * (docs/specs/0004-diary.md, docs/specs/ui/0004-history-and-edit.md). The start is anchored once per
 * collection, so opening History again after midnight re-anchors the first page. Manual glucose
 * readings and all active insulin doses (air shots included) are merged newest first and grouped by
 * each record's own local day; sensor readings stay off History (D118).
 */
class ObserveHistoryUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val clock: Clock,
) {
    fun observe(loadedPages: Flow<Int> = flowOf(1)): Flow<HistoryFeed> = flow {
        val nowUtcEpochMs = clock.nowUtcEpochMs()
        emitAll(feedFrom(nowUtcEpochMs, loadedPages))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun feedFrom(nowUtcEpochMs: Long, loadedPages: Flow<Int>): Flow<HistoryFeed> =
        loadedPages
            .map { it.coerceAtLeast(1) }
            .distinctUntilChanged()
            .flatMapLatest { pages ->
                val fromUtcEpochMs = nowUtcEpochMs - pages.toLong() * PAGE_MS
                combine(
                    glucoseRepository.observeReadingsFrom(fromUtcEpochMs),
                    insulinRepository.observeDosesFrom(fromUtcEpochMs),
                    glucoseRepository.observeHasReadingsBefore(SourceId.MANUAL, fromUtcEpochMs),
                    insulinRepository.observeHasDosesBefore(fromUtcEpochMs),
                ) { readings, doses, hasOlderGlucose, hasOlderDose ->
                    val records = buildList {
                        addAll(
                            readings
                                .filter { it.source == SourceId.MANUAL }
                                .map(HistoryRecord::Glucose),
                        )
                        addAll(doses.map(HistoryRecord::Insulin))
                    }
                    buildFeed(records, hasMore = hasOlderGlucose || hasOlderDose)
                }
            }

    private fun buildFeed(records: List<HistoryRecord>, hasMore: Boolean): HistoryFeed {
        val sorted = records.sortedWith(
            compareByDescending<HistoryRecord> { it.eventTime.utcEpochMs }
                .thenByDescending { it.id },
        )
        val days = sorted
            .groupBy { it.eventTime.localEpochDay }
            .map { (localEpochDay, dayRecords) -> HistoryDay(localEpochDay, dayRecords) }
            .sortedByDescending { it.localEpochDay }
        return HistoryFeed(days = days, hasMore = hasMore)
    }

    private companion object {
        const val PAGE_MS = 7L * 24 * 60 * 60 * 1_000
    }
}
