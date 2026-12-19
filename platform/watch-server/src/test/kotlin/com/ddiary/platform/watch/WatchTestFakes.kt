package com.ddiary.platform.watch

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal const val NOW = 1_700_000_000_000L

internal fun reading(
    mgDl: Double,
    timeMs: Long,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
) = GlucoseReading(
    id = "r$timeMs",
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(timeMs, 0),
    source = SourceId.MANUAL,
    externalId = null,
    updatedAtMs = timeMs,
)

internal class FakeReadings(
    initial: List<GlucoseReading> = emptyList(),
    unit: DisplayUnit = DisplayUnit.MG_DL,
) : WatchReadings {
    val all = MutableStateFlow(initial)
    val unit = MutableStateFlow(unit)

    override fun latest(): Flow<GlucoseReading?> = all.map { list -> list.maxByOrNull { it.eventTime.utcEpochMs } }

    override fun between(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        all.map { list -> list.filter { it.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs } }

    override fun displayUnit(): Flow<DisplayUnit> = unit
}

internal class FixedClock(var epochMs: Long = NOW) : Clock {
    override fun nowUtcEpochMs() = epochMs

    override fun currentUtcOffsetSeconds() = 0
}

internal class CountingIds : IdGenerator {
    private var next = 0

    override fun nextId() = "id-${next++}"
}

internal class RecordingLogger : Logger {
    val records = mutableListOf<LogRecord>()

    @Synchronized
    override fun log(record: LogRecord) {
        records += record
    }

    @Synchronized
    fun codes() = records.map { it.eventCode.value }
}

internal fun dependencies(
    readings: WatchReadings,
    logger: Logger = RecordingLogger(),
    extension: suspend () -> WatchExtension = { WatchExtension.EMPTY },
) = WatchServerDependencies(
    readings,
    FixedClock(),
    CountingIds(),
    logger,
    batteryPercent = { 77 },
    extension = extension,
)
