package com.ddiary.calibration

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.SensorReading
import com.ddiary.dataf.SensorReadingRepository
import com.ddiary.dataf.SensorSession
import com.ddiary.dataf.SensorSessionRepository
import com.ddiary.diary.GlucoseHistoryReadRepository
import com.ddiary.diary.GlucoseHomeReadRepository
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow

internal class FakeClock(var epochMs: Long) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

internal class FakeSessionRepository : SensorSessionRepository {
    val sessions = mutableListOf<SensorSession>()
    var failure: Throwable? = null

    override suspend fun startOrResume(serial: String, family: String, startedAt: EventTime): SensorSession {
        failure?.let { throw it }
        sessions.firstOrNull { it.serial == serial }?.let { return it }
        for (i in sessions.indices) {
            if (sessions[i].endedAtMs == null) sessions[i] = sessions[i].copy(endedAtMs = startedAt.utcEpochMs)
        }
        val session = SensorSession("s-${sessions.size + 1}", serial, family, startedAt, null, "active", 0L)
        sessions += session
        return session
    }

    override suspend fun updateState(serial: String, state: String, at: EventTime) = Unit

    override suspend fun end(serial: String, at: EventTime) = Unit

    override fun observeCurrent(): Flow<SensorSession?> = flow { emit(sessions.firstOrNull { it.endedAtMs == null }) }

    override suspend fun findBySerial(serial: String): SensorSession? = sessions.firstOrNull { it.serial == serial }
}

internal class FakeReadingRepository : SensorReadingRepository {
    val stored = mutableMapOf<String, MutableMap<Int, SensorReading>>()
    var failure: Throwable? = null
    var readFailure: Throwable? = null

    override suspend fun upsertAll(serial: String, readings: List<SensorReading>) {
        failure?.let { throw it }
        val bySerial = stored.getOrPut(serial) { mutableMapOf() }
        for (reading in readings) {
            val existing = bySerial[reading.sensorMinute]
            if (existing == null || reading.origin.ordinal <= existing.origin.ordinal) {
                bySerial[reading.sensorMinute] = reading
            }
        }
    }

    override suspend fun readBetween(serial: String, fromUtcMs: Long, toUtcMs: Long): List<SensorReading> {
        readFailure?.let { throw it }
        return stored[serial].orEmpty().values
            .filter { it.time.utcEpochMs in fromUtcMs until toUtcMs }
            .sortedBy { it.time.utcEpochMs }
    }

    override suspend fun latest(serial: String): SensorReading? =
        stored[serial].orEmpty().values.maxByOrNull { it.time.utcEpochMs }
}

/** Keeps one active row per `(source, externalId)`; a higher `sourceRevision` replaces it, others are ignored. */
internal class FakeGlucoseRepository : GlucoseRepository {
    val rows = mutableMapOf<Pair<SourceId, String>, GlucoseReading>()
    var failure: Throwable? = null
    var importCalls = 0

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult {
        importCalls++
        failure?.let { throw it }
        var written = 0
        var ignored = 0
        for (write in writes.filterIsInstance<GlucoseImportWrite.Active>()) {
            val key = write.reading.source to checkNotNull(write.reading.externalId)
            val existing = rows[key]
            val newer = existing == null || (write.reading.sourceRevision ?: 0L) > (existing.sourceRevision ?: 0L)
            if (newer) {
                rows[key] = write.reading
                written++
            } else {
                ignored++
            }
        }
        return GlucoseImportWriteResult(written, ignored)
    }

    override suspend fun save(reading: GlucoseReading) = Unit

    override suspend fun findActiveById(id: String): GlucoseReading? = null

    override suspend fun update(reading: GlucoseReading) = Unit

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = rows.values
        .filter {
            it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value.mgDl, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> = MutableStateFlow(rows.values.toList())

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = MutableStateFlow(rows.values.toList())

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = emptyFlow()

    override fun observeReadingsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        emptyFlow()

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> = emptyFlow()

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        emptyFlow()

    override fun observeLatestReading(): Flow<GlucoseReading?> = emptyFlow()

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> = emptyFlow()

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = emptyFlow()
}
