package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.SourceId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

internal const val RANGE_STATUS_FRESH_MS = 15L * 60L * 1_000L
private const val DEFAULT_REFRESH_INTERVAL_MS = 30_000L

/** Observes the range status of the header's latest reading (docs/specs/ui/0014-level-b-basics.md §2). */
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
    }.flatMapLatest {
        combine(
            glucoseRepository.observeLatestReading(),
            observeTargetRange(),
        ) { reading, range ->
            latestRangeStatus(reading, range, clock.nowUtcEpochMs())
        }
    }.distinctUntilChanged()
}

/**
 * Status of the header's latest [reading] against [range], or `null` when there is none or a
 * non-manual reading is older than 15 minutes (UI spec 0014 §2, UI spec 0006 §2).
 */
internal fun latestRangeStatus(
    reading: GlucoseReading?,
    range: TargetRange,
    nowUtcEpochMs: Long,
): RangeStatus? {
    if (reading == null) return null
    val fresh = reading.source == SourceId.MANUAL ||
        nowUtcEpochMs - reading.eventTime.utcEpochMs <= RANGE_STATUS_FRESH_MS
    return if (fresh) range.statusOf(reading.value, reading.status) else null
}
