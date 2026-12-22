package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestCoroutineScheduler

private val READING_ORDER = compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }

internal class FakeGlucoseRepository : GlucoseRepository {
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun save(reading: GlucoseReading) {
        readings.value = readings.value.filterNot { it.id == reading.id } + reading
    }

    override suspend fun findActiveById(id: String): GlucoseReading? =
        readings.value.lastOrNull { it.id == id && it.id !in deletedIds.value }

    override suspend fun update(reading: GlucoseReading) {
        readings.value = readings.value.map { if (it.id == reading.id) reading else it }
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        if (id in deletedIds.value || readings.value.none { it.id == id }) return false
        deletedIds.value = deletedIds.value + id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        if (id !in deletedIds.value) return false
        deletedIds.value = deletedIds.value - id
        return true
    }

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = readings.value
        .filter {
            it.id !in deletedIds.value &&
                it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted -> visible(list, deleted) }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> =
        readings.map { it.sortedWith(READING_ORDER) }

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            visible(list, deleted).filter { it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            visible(list, deleted).filter {
                it.source == SourceId.MANUAL && it.eventTime.utcEpochMs >= fromUtcEpochMs
            }
        }

    override fun observeReadingsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            visible(list, deleted).filter { it.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs }
        }

    override fun observeLatestReading(): Flow<GlucoseReading?> =
        combine(readings, deletedIds) { list, deleted -> visible(list, deleted).lastOrNull() }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedIds) { list, deleted ->
            visible(list, deleted).filter { it.source == SourceId.MANUAL }.reversed().take(limit.toInt())
        }

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult {
        val active = writes.filterIsInstance<GlucoseImportWrite.Active>().map { it.reading }
        readings.value = readings.value + active
        return GlucoseImportWriteResult(written = active.size, ignored = writes.size - active.size)
    }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
        combine(readings, deletedIds) { list, deleted ->
            list.any {
                it.id !in deleted &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    (source == null || it.source == source) &&
                    it.eventTime.utcEpochMs < utcEpochMs
            }
        }

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        if (!filter.matchGlucose) {
            flowOf(emptyList())
        } else {
            observeReadings().map { list -> list.filter { it.source == source } }
        }

    fun emit(readings: List<GlucoseReading>) {
        this.readings.value = readings
    }

    private fun visible(list: List<GlucoseReading>, deleted: Set<String>): List<GlucoseReading> =
        list.filter { it.id !in deleted && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
            .sortedWith(READING_ORDER)
}

internal class FakeLevelBSettingsStore(initial: TargetRange? = null) : LevelBSettingsStore {
    val saved = mutableListOf<TargetRange>()
    var failure: Throwable? = null
    private val targetRange = MutableStateFlow(initial)
    private val analyticsPeriod = MutableStateFlow<AnalyticsPeriod?>(null)
    val savedPeriods = mutableListOf<AnalyticsPeriod>()

    override fun observeTargetRange(): Flow<TargetRange?> = targetRange

    override suspend fun saveTargetRange(range: TargetRange) {
        failure?.let { throw it }
        saved += range
        targetRange.value = range
    }

    override fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?> = analyticsPeriod

    override suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod) {
        failure?.let { throw it }
        savedPeriods += period
        analyticsPeriod.value = period
    }

    private val alertSettings = MutableStateFlow(AlertSettings())

    override fun observeAlertSettings(): Flow<AlertSettings> = alertSettings

    override suspend fun saveAlertSettings(settings: AlertSettings) {
        alertSettings.value = settings
    }

    fun emit(range: TargetRange?) {
        targetRange.value = range
    }

    fun emitAlertSettings(settings: AlertSettings) {
        alertSettings.value = settings
    }

    private val dextroseGrams = MutableStateFlow<Double?>(null)

    override fun observeDextroseTabletGrams(): Flow<Double?> = dextroseGrams

    override suspend fun saveDextroseTabletGrams(grams: Double) {
        dextroseGrams.value = grams
    }
}

internal class FixedClock(var epochMs: Long) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class VirtualTimeClock(
    private val baseEpochMs: Long,
    private val scheduler: TestCoroutineScheduler,
) : Clock {
    override fun nowUtcEpochMs(): Long = baseEpochMs + scheduler.currentTime

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}
