package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

private const val DELTA_WINDOW_MS = 5L * 60L * 1_000L
private const val CHANNEL_WINDOW_MS = 16L * 60L * 1_000L
private const val REFERENCE_TOLERANCE_MS = 150L * 1_000L
private const val MAX_TREND_AGE_MS = 6L * 60L * 1_000L
private const val OBSERVATION_WINDOW_MS = CHANNEL_WINDOW_MS + MAX_TREND_AGE_MS
private const val DEFAULT_REFRESH_INTERVAL_MS = 30L * 1_000L
private const val FLAT_BELOW_MG_DL = 5.0
private const val RISING_BELOW_MG_DL = 9.0
private const val FAST_BELOW_MG_DL = 18.0
private val FLAGGED_STATUSES = setOf(GlucosePlausibilityStatus.LO, GlucosePlausibilityStatus.HI)
private val READING_ORDER = compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }

/**
 * Observes the app-computed descriptive 5-minute difference for the latest reading, recomputed
 * when readings change and on every refresh tick so the trend clears once the latest reading is
 * older than six minutes; a source-provided trend wins over this one
 * (docs/specs/0007-insights.md §3).
 */
class ObserveGlucoseTrendUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val clock: Clock,
    private val refreshIntervalMs: Long = DEFAULT_REFRESH_INTERVAL_MS,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<GlucoseTrend?> = flow {
        while (true) {
            emit(clock.nowUtcEpochMs())
            delay(refreshIntervalMs)
        }
    }.flatMapLatest { tickNow ->
        glucoseRepository.observeReadingsFrom(tickNow - OBSERVATION_WINDOW_MS)
            .map { readings -> computeGlucoseTrend(readings, clock.nowUtcEpochMs()) }
    }.distinctUntilChanged()
}

/**
 * Pure five-minute difference and descriptive arrow for the newest standard-visible automatic
 * reading (docs/specs/0007-insights.md §3). Manual and `IMPLAUSIBLE` readings are ignored; a
 * flagged newest reading (`LO`/`HI`), a reference gap, too few neighbours, or a latest reading
 * older than six minutes yields no trend.
 */
internal fun computeGlucoseTrend(
    readings: List<GlucoseReading>,
    nowUtcEpochMs: Long,
): GlucoseTrend? {
    val automatic = readings.filter {
        it.source != SourceId.MANUAL && it.eventTime.utcEpochMs <= nowUtcEpochMs
    }
    val newestVisible = automatic
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        .maxWithOrNull(READING_ORDER)
    val latest = automatic
        .filter { it.status == GlucosePlausibilityStatus.OK }
        .maxWithOrNull(READING_ORDER)
    if (latest == null ||
        newestVisible?.status in FLAGGED_STATUSES ||
        nowUtcEpochMs - latest.eventTime.utcEpochMs > MAX_TREND_AGE_MS
    ) {
        return null
    }
    val channel = channelReadingsOf(latest, automatic)
    return trendFromChannel(channel, latest.eventTime.utcEpochMs)
}

private fun channelReadingsOf(
    latest: GlucoseReading,
    automatic: List<GlucoseReading>,
): List<GlucoseReading> {
    val latestTimeMs = latest.eventTime.utcEpochMs
    return automatic
        .filter {
            it.status == GlucosePlausibilityStatus.OK &&
                it.source == latest.source &&
                it.sourceChannel == latest.sourceChannel &&
                it.eventTime.utcEpochMs in latestTimeMs - CHANNEL_WINDOW_MS..latestTimeMs
        }
        .sortedWith(READING_ORDER)
}

private fun trendFromChannel(channel: List<GlucoseReading>, latestTimeMs: Long): GlucoseTrend? {
    val referenceIndex = referenceIndexIn(channel, latestTimeMs)
    val delta = referenceIndex?.let { index ->
        val latestSmoothed = smoothedMgDl(channel, channel.lastIndex)
        val referenceSmoothed = smoothedMgDl(channel, index)
        if (latestSmoothed != null && referenceSmoothed != null) {
            latestSmoothed - referenceSmoothed
        } else {
            null
        }
    }
    return delta?.let { GlucoseTrend(delta5MgDl = it, arrow = trendArrowFor(it)) }
}

private fun referenceIndexIn(channel: List<GlucoseReading>, latestTimeMs: Long): Int? {
    val targetMs = latestTimeMs - DELTA_WINDOW_MS
    return channel.indices
        .filter { abs(channel[it].eventTime.utcEpochMs - targetMs) <= REFERENCE_TOLERANCE_MS }
        .minWithOrNull(
            compareBy<Int> { abs(channel[it].eventTime.utcEpochMs - targetMs) }
                .thenByDescending { channel[it].eventTime.utcEpochMs }
                .thenByDescending { channel[it].id },
        )
}

private fun smoothedMgDl(channel: List<GlucoseReading>, index: Int): Double? =
    if (index < 2) {
        null
    } else {
        listOf(channel[index - 2], channel[index - 1], channel[index])
            .map { it.value.mgDl }
            .sorted()[1]
    }

private fun trendArrowFor(delta5MgDl: Double): TrendArrow {
    val magnitude = abs(delta5MgDl)
    return when {
        magnitude < FLAT_BELOW_MG_DL -> TrendArrow.FLAT
        magnitude < RISING_BELOW_MG_DL -> risingOrFalling(delta5MgDl, TrendArrow.RISING, TrendArrow.FALLING)
        magnitude < FAST_BELOW_MG_DL -> risingOrFalling(
            delta5MgDl,
            TrendArrow.RISING_FAST,
            TrendArrow.FALLING_FAST,
        )
        else -> risingOrFalling(delta5MgDl, TrendArrow.RISING_VERY_FAST, TrendArrow.FALLING_VERY_FAST)
    }
}

private fun risingOrFalling(delta5MgDl: Double, rising: TrendArrow, falling: TrendArrow): TrendArrow =
    if (delta5MgDl > 0.0) rising else falling
