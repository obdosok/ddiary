package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Period analytics for the chosen [AnalyticsPeriod] (docs/specs/0007-insights.md §5): one
 * read and one computation per collect, per period change, per target-range change and per
 * [refresh]; a newer trigger cancels an older read, and the result of an older computation is
 * dropped. Storage failures propagate.
 */
class ObservePeriodMetricsUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val settings: LevelBSettingsStore,
    private val observeTargetRange: ObserveTargetRangeUseCase,
    private val clock: Clock,
    private val computeDispatcher: CoroutineDispatcher,
) {
    private val refreshes = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<PeriodMetrics> = combine(
        settings.observeAnalyticsPeriod().map { it ?: AnalyticsPeriod.DEFAULT }.distinctUntilChanged(),
        observeTargetRange(),
        refreshes,
    ) { period, range, _ -> period to range }
        .mapLatest { (period, range) ->
            val now = clock.nowUtcEpochMs()
            val samples = glucoseRepository.readAutomaticSamplesBetween(now - period.days * MS_PER_DAY, now)
            withContext(computeDispatcher) { computePeriodMetrics(samples, range, period, now) }
        }

    fun refresh() {
        refreshes.update { it + 1 }
    }

    suspend fun selectPeriod(period: AnalyticsPeriod) {
        settings.saveAnalyticsPeriod(period)
    }
}
