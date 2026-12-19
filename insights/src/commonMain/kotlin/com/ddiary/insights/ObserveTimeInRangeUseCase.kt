package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.math.floor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

internal const val WINDOW_MS = 24L * 60L * 60L * 1_000L
internal const val SLOT_MS = 5L * 60L * 1_000L
internal const val SLOT_COUNT = 288
private const val PERCENT_SCALE = 100.0
private const val ROUNDING_OFFSET = 0.5

/**
 * Observes 24-hour time in range over automatic standard-visible readings, recomputed when
 * readings or the target range change and on every refresh tick (docs/specs/0007-insights.md §2).
 */
class ObserveTimeInRangeUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val observeTargetRange: ObserveTargetRangeUseCase,
    private val clock: Clock,
    private val refreshIntervalMs: Long = SLOT_MS,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<TimeInRange> = flow {
        while (true) {
            emit(clock.nowUtcEpochMs())
            delay(refreshIntervalMs)
        }
    }.flatMapLatest { tickNow ->
        combine(
            glucoseRepository.observeReadingsFrom(tickNow - WINDOW_MS),
            observeTargetRange(),
        ) { readings, range ->
            computeTimeInRange(readings, range, clock.nowUtcEpochMs())
        }
    }
}

/**
 * Pure 24-hour TIR computation: manual and `IMPLAUSIBLE` readings and readings outside
 * `(now - 24 h, now]` are ignored; each of the 288 five-minute slots takes its newest reading
 * (ties by larger id), so overlapping channels count once (docs/specs/0007-insights.md §2, D142).
 */
internal fun computeTimeInRange(
    readings: List<GlucoseReading>,
    range: TargetRange,
    nowUtcEpochMs: Long,
): TimeInRange {
    val windowStart = nowUtcEpochMs - WINDOW_MS
    val newestBySlot = mutableMapOf<Int, GlucoseReading>()
    for (reading in readings) {
        val time = reading.eventTime.utcEpochMs
        if (!isAutomaticVisible(reading) || !isInWindow(time, windowStart, nowUtcEpochMs)) {
            continue
        }
        val slot = ((nowUtcEpochMs - time) / SLOT_MS).toInt()
        val current = newestBySlot[slot]
        if (current == null || isNewer(reading, current)) {
            newestBySlot[slot] = reading
        }
    }
    if (newestBySlot.isEmpty()) return TimeInRange.NoData
    val counts = newestBySlot.values.groupingBy { range.statusOf(it.value, it.status) }.eachCount()
    val inRangeCount = counts[RangeStatus.IN_RANGE] ?: 0
    val percent = floor(inRangeCount * PERCENT_SCALE / newestBySlot.size + ROUNDING_OFFSET).toInt()
    return TimeInRange.Measured(
        percent = percent,
        coverage = newestBySlot.size.toDouble() / SLOT_COUNT.toDouble(),
        belowShare = (counts[RangeStatus.BELOW] ?: 0).toDouble() / newestBySlot.size,
        aboveShare = (counts[RangeStatus.ABOVE] ?: 0).toDouble() / newestBySlot.size,
    )
}

private fun isAutomaticVisible(reading: GlucoseReading): Boolean =
    reading.source != SourceId.MANUAL && reading.status != GlucosePlausibilityStatus.IMPLAUSIBLE

private fun isInWindow(timeUtcEpochMs: Long, windowStart: Long, nowUtcEpochMs: Long): Boolean =
    timeUtcEpochMs > windowStart && timeUtcEpochMs <= nowUtcEpochMs

private fun isNewer(candidate: GlucoseReading, current: GlucoseReading): Boolean {
    val candidateTime = candidate.eventTime.utcEpochMs
    val currentTime = current.eventTime.utcEpochMs
    return candidateTime > currentTime || (candidateTime == currentTime && candidate.id > current.id)
}
