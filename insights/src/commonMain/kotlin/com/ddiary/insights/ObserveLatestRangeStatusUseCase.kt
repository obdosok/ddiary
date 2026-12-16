package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

internal const val RANGE_STATUS_FRESH_MS = 15L * 60L * 1_000L
internal const val RANGE_STATUS_LOOKBACK_MS = 20L * 60L * 1_000L
private const val DEFAULT_REFRESH_INTERVAL_MS = 30_000L

/**
 * Observes the range status of the newest fresh automatic reading for the header badge
 * (docs/specs/0007-insights.md §4, docs/specs/ui/0014-level-b-basics.md §2).
 */
class ObserveLatestRangeStatusUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val observeTargetRange: ObserveTargetRangeUseCase,
    private val clock: Clock,
    private val refreshIntervalMs: Long = DEFAULT_REFRESH_INTERVAL_MS,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<RangeStatus?> = flow {
        while (true) {
            emit(clock.nowUtcEpochMs())
            delay(refreshIntervalMs)
        }
    }.flatMapLatest { tickNow ->
        combine(
            glucoseRepository.observeReadingsFrom(tickNow - RANGE_STATUS_LOOKBACK_MS),
            observeTargetRange(),
        ) { readings, range ->
            latestRangeStatus(readings, range, clock.nowUtcEpochMs())
        }
    }.distinctUntilChanged()
}

/**
 * Status of the newest automatic non-`IMPLAUSIBLE` reading at or before [nowUtcEpochMs], or `null`
 * when there is none or it is older than 15 minutes (docs/specs/ui/0014-level-b-basics.md §2).
 */
internal fun latestRangeStatus(
    readings: List<GlucoseReading>,
    range: TargetRange,
    nowUtcEpochMs: Long,
): RangeStatus? {
    val newest = readings
        .filter { it.source != SourceId.MANUAL && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        .filter { it.eventTime.utcEpochMs <= nowUtcEpochMs }
        .maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
    return when {
        newest == null -> null
        nowUtcEpochMs - newest.eventTime.utcEpochMs > RANGE_STATUS_FRESH_MS -> null
        else -> range.statusOf(newest.value, newest.status)
    }
}
