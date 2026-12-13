package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.Glucose_reading
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * SQLDelight adapter for [GlucoseRepository]; the observation dispatcher is injected so tests and the
 * composition root choose the context instead of the adapter hard-coding one (docs/specs/0003-core-data.md;
 * ADR 0007).
 */
class SqlDelightGlucoseRepository(
    private val database: LevelADatabase,
    private val observationDispatcher: CoroutineDispatcher,
) : GlucoseRepository {
    private val queries = database.glucoseReadingQueries

    override suspend fun save(reading: GlucoseReading) {
        database.transaction {
            queries.insert(
                id = reading.id,
                timestamp_utc_ms = reading.eventTime.utcEpochMs,
                utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
                mg_dl = reading.value.mgDl,
                plausibility_status = reading.status.name,
                source = reading.source.value,
                external_id = reading.externalId,
                source_revision = null,
                updated_at_ms = reading.updatedAtMs,
                deleted_at_ms = null,
            )
        }
    }

    override fun observeReadings(): Flow<List<GlucoseReading>> =
        queries.selectVisible().asFlow().mapToList(observationDispatcher).map { rows -> rows.map(::toReading) }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> =
        queries.selectAllForAudit().asFlow().mapToList(observationDispatcher).map { rows -> rows.map(::toReading) }

    private fun toReading(row: Glucose_reading): GlucoseReading = GlucoseReading(
        id = row.id,
        value = GlucoseValue.fromMgDl(row.mg_dl),
        status = GlucosePlausibilityStatus.valueOf(row.plausibility_status),
        eventTime = EventTime(utcEpochMs = row.timestamp_utc_ms, utcOffsetSeconds = row.utc_offset_sec.toInt()),
        source = SourceId(row.source),
        externalId = row.external_id,
        updatedAtMs = row.updated_at_ms,
    )
}
