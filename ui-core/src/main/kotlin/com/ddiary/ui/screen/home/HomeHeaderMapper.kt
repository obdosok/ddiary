package com.ddiary.ui.screen.home

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

internal fun mapHeaderReading(
    reading: GlucoseReading,
    nowMs: Long,
    display: HomeDisplay,
    syncResult: HeaderSyncResult? = null,
    sourceTrend: HeaderSourceTrend? = null,
): HomeHeaderReading = mapHeaderReading(reading, nowMs, display.glucose, syncResult, sourceTrend)

internal fun mapHeaderReading(
    reading: GlucoseReading,
    nowMs: Long,
    glucose: ManualGlucoseDisplay,
    syncResult: HeaderSyncResult? = null,
    sourceTrend: HeaderSourceTrend? = null,
): HomeHeaderReading {
    val elapsedMs = (nowMs - reading.eventTime.utcEpochMs).coerceAtLeast(0L)
    val source = headerSource(reading.source)
    val freshness = when {
        source == HomeHeaderSource.FINGERSTICK -> HomeHeaderFreshness.FRESH
        elapsedMs <= FRESH_LIMIT_MS -> HomeHeaderFreshness.FRESH
        elapsedMs <= NO_DATA_LIMIT_MS -> HomeHeaderFreshness.STALE
        else -> HomeHeaderFreshness.NO_DATA
    }
    return HomeHeaderReading(
        valueText = glucose.formatter.formatValue(reading.value, glucose.unit),
        unitText = glucose.formatter.formatUnit(glucose.unit),
        age = ageBetweenUtcMs(reading.eventTime.utcEpochMs, nowMs),
        isOutOfRange = reading.status == GlucosePlausibilityStatus.OUT_OF_RANGE,
        source = source,
        freshness = freshness,
        syncResult = syncResult,
        sourceTrend = sourceTrend,
        sourceId = reading.source,
    )
}

private fun headerSource(source: SourceId): HomeHeaderSource = when (source) {
    SourceId.LOCAL_COMPANION -> HomeHeaderSource.COMPANION
    SourceId.MANUAL -> HomeHeaderSource.FINGERSTICK
    else -> HomeHeaderSource.OTHER
}

private const val MINUTE_MS = 60_000L
private const val FRESH_LIMIT_MS = 15 * MINUTE_MS
private const val NO_DATA_LIMIT_MS = 60 * MINUTE_MS
