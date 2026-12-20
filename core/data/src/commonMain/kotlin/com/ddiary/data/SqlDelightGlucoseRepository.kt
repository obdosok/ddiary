package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.Glucose_reading
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseHistoryReadRepository
import com.ddiary.diary.GlucoseHomeReadRepository
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSampleReadRepository
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [GlucoseRepository]; the injected I/O dispatcher runs both writes and
 * observations, so composition roots keep SQLite off the main thread and never hard-code one
 * (docs/specs/0003-core-data.md; ADR 0007).
 */
class SqlDelightGlucoseRepository(
    database: LevelADatabase,
    ioDispatcher: CoroutineDispatcher,
) : SqlDelightRecordActions(
    database = database,
    ioDispatcher = ioDispatcher,
    softDeleteQuery = { id, deletedAtMs ->
        database.glucoseReadingQueries.softDeleteActive(deleted_at_ms = deletedAtMs, id = id)
    },
    restoreQuery = { id -> database.glucoseReadingQueries.restoreDeleted(id = id) },
),
    GlucoseHomeReadRepository by SqlDelightGlucoseHomeReader(database, ioDispatcher),
    GlucoseHistoryReadRepository by SqlDelightGlucoseHistoryReader(database, ioDispatcher),
    GlucoseSampleReadRepository by SqlDelightGlucoseSampleReader(database, ioDispatcher),
    GlucoseRepository {
    private val queries = database.glucoseReadingQueries
    private val importWriter = GlucoseImportWriter(queries)

    override suspend fun save(reading: GlucoseReading): Unit = withContext(ioDispatcher) {
        database.transaction {
            importWriter.insertReading(reading, reading.externalId)
        }
    }

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult =
        withContext(ioDispatcher) {
            var written = 0
            var ignored = 0
            database.transaction {
                for (write in writes) {
                    if (importWriter.apply(write)) written++ else ignored++
                }
            }
            GlucoseImportWriteResult(written = written, ignored = ignored)
        }

    override suspend fun findActiveById(id: String): GlucoseReading? = withContext(ioDispatcher) {
        queries.selectActiveById(id).executeAsOneOrNull()?.let(::toReading)
    }

    override suspend fun update(reading: GlucoseReading): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.updateActive(
                id = reading.id,
                timestamp_utc_ms = reading.eventTime.utcEpochMs,
                utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
                mg_dl = reading.value.mgDl,
                plausibility_status = reading.status.name,
                updated_at_ms = reading.updatedAtMs,
            )
        }
    }

    override fun observeReadings(): Flow<List<GlucoseReading>> =
        queries.selectVisible().asFlow().mapToList(ioDispatcher).map { rows -> rows.map(::toReading) }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> =
        queries.selectAllForAudit().asFlow().mapToList(ioDispatcher).map { rows -> rows.map(::toReading) }

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        queries.selectVisibleFrom(fromUtcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map(::toReading) }

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> =
        queries.selectVisibleBetween(from_utc_ms = fromUtcEpochMs, to_utc_ms = toUtcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map(::toReading) }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
        if (source == null) {
            queries.selectHasAnyVisibleBefore(utcEpochMs)
                .asFlow()
                .mapToList(ioDispatcher)
                .map { results -> results.first() }
        } else {
            queries.selectHasVisibleBefore(source.value, utcEpochMs)
                .asFlow()
                .mapToList(ioDispatcher)
                .map { results -> results.first() }
        }

    override fun observeSearchReadings(
        source: SourceId,
        filter: HistorySearchFilter,
    ): Flow<List<GlucoseReading>> =
        if (!filter.matchGlucose) {
            flowOf(emptyList())
        } else {
            queries.selectSearchReadingsBySource(source.value)
                .asFlow()
                .mapToList(ioDispatcher)
                .map { rows -> rows.map(::toReading) }
        }

}

internal fun toReading(row: Glucose_reading): GlucoseReading = GlucoseReading(
    id = row.id,
    value = GlucoseValue.fromMgDl(row.mg_dl),
    status = GlucosePlausibilityStatus.valueOf(row.plausibility_status),
    eventTime = EventTime(utcEpochMs = row.timestamp_utc_ms, utcOffsetSeconds = row.utc_offset_sec.toInt()),
    source = SourceId(row.source),
    externalId = row.external_id,
    updatedAtMs = row.updated_at_ms,
    sourceRevision = row.source_revision,
    sourceChannel = row.source_channel,
)
