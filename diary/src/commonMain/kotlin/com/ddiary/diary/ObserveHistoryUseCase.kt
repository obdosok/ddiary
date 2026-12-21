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
 * readings, active insulin doses (air shots included), and active meals are merged newest first and
 * grouped by each record's own local day; sensor readings stay off History (D118).
 */
class ObserveHistoryUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
    private val activityRepository: ActivityRepository,
    private val clock: Clock,
) {
    private val searchHistory = SearchHistoryUseCase(glucoseRepository, insulinRepository, mealRepository)

    fun search(query: String, terms: HistorySearchTerms): Flow<HistoryFeed> =
        searchHistory.search(query, terms)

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
                val hasOlder = combine(
                    glucoseRepository.observeHasReadingsBefore(SourceId.MANUAL, fromUtcEpochMs),
                    insulinRepository.observeHasDosesBefore(fromUtcEpochMs),
                    mealRepository.observeHasMealsBefore(fromUtcEpochMs),
                    activityRepository.observeSessions(Long.MIN_VALUE, fromUtcEpochMs - 1)
                        .map { sessions -> sessions.any { it.start.utcEpochMs < fromUtcEpochMs } },
                ) { hasOlderGlucose, hasOlderDose, hasOlderMeal, hasOlderSession ->
                    hasOlderGlucose || hasOlderDose || hasOlderMeal || hasOlderSession
                }
                combine(
                    glucoseRepository.observeManualReadingsFrom(fromUtcEpochMs),
                    insulinRepository.observeDosesFrom(fromUtcEpochMs),
                    mealRepository.observeMealsBetween(fromUtcEpochMs, Long.MAX_VALUE),
                    activityRepository.observeSessions(fromUtcEpochMs, Long.MAX_VALUE),
                    hasOlder,
                ) { readings, doses, meals, sessions, more ->
                    val records = buildList {
                        addAll(readings.map(HistoryRecord::Glucose))
                        addAll(doses.map(HistoryRecord::Insulin))
                        addAll(meals.map(HistoryRecord::Meal))
                        // Overlap reads also return a session that began before this page; it belongs to the older one.
                        addAll(sessions.filter { it.start.utcEpochMs >= fromUtcEpochMs }.map(HistoryRecord::Activity))
                    }
                    buildHistoryFeed(records, hasMore = more)
                }
            }

    private companion object {
        const val PAGE_MS = 7L * 24 * 60 * 60 * 1_000
    }
}
