package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InsulinHomeReadRepository
import com.ddiary.diary.InsulinImportRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [InsulinRepository]; the injected I/O dispatcher runs both writes and
 * the reads, so composition roots keep SQLite off the main thread (docs/specs/0003-core-data.md).
 * The duplicate query joins the catalog for the category and reports the nearest active manual or
 * NFC dose in the inclusive window; the latest-insulin query returns the insulin of the latest
 * active non-air-shot dose of a category; the visible observation hides air shots and
 * soft-deleted rows (docs/specs/0004-diary.md).
 */
class SqlDelightInsulinRepository(
    database: LevelADatabase,
    ioDispatcher: CoroutineDispatcher,
) : SqlDelightRecordActions(
    database = database,
    ioDispatcher = ioDispatcher,
    softDeleteQuery = { id, deletedAtMs ->
        database.insulinDoseQueries.softDeleteActive(deleted_at_ms = deletedAtMs, id = id)
    },
    restoreQuery = { id -> database.insulinDoseQueries.restoreDeleted(id = id) },
), InsulinRepository,
    InsulinImportRepository by SqlDelightInsulinImporter(database, ioDispatcher),
    InsulinRangeReadRepository by SqlDelightInsulinRangeReader(database, ioDispatcher),
    InsulinHomeReadRepository by SqlDelightInsulinHomeReader(database, ioDispatcher) {
    private val queries = database.insulinDoseQueries

    override suspend fun save(record: InsulinRecord): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insert(
                id = record.id,
                insulin_id = record.insulinId,
                dose_units = record.dose.units,
                timestamp_utc_ms = record.eventTime.utcEpochMs,
                utc_offset_sec = record.eventTime.utcOffsetSeconds.toLong(),
                injection_site = record.injectionSite?.value,
                injection_side = record.injectionSide?.name,
                is_air_shot = if (record.isAirShot) 1L else 0L,
                source = record.source.value,
                external_id = record.externalId,
                source_revision = null,
                updated_at_ms = record.updatedAtMs,
                deleted_at_ms = null,
            )
        }
    }

    override suspend fun findActiveById(id: String): InsulinRecord? = withContext(ioDispatcher) {
        queries.selectActiveById(id) { rowId, insulinId, doseUnits, timestampUtcMs, utcOffsetSec,
            injectionSite, injectionSide, isAirShot, source, externalId, sourceRevision, updatedAtMs, _,
            _, rowCategory ->
            InsulinRecord(
                id = rowId,
                insulinId = insulinId,
                category = InsulinCategory.valueOf(rowCategory),
                dose = InsulinUnits(doseUnits),
                eventTime = EventTime(utcEpochMs = timestampUtcMs, utcOffsetSeconds = utcOffsetSec.toInt()),
                injectionSite = injectionSite?.let(::InjectionSite),
                injectionSide = injectionSide?.let(InjectionSide::valueOf),
                isAirShot = isAirShot != 0L,
                source = SourceId(source),
                externalId = externalId,
                updatedAtMs = updatedAtMs,
                sourceRevision = sourceRevision,
            )
        }.executeAsOneOrNull()
    }

    override suspend fun update(record: InsulinRecord): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.updateActive(
                id = record.id,
                insulin_id = record.insulinId,
                dose_units = record.dose.units,
                timestamp_utc_ms = record.eventTime.utcEpochMs,
                utc_offset_sec = record.eventTime.utcOffsetSeconds.toLong(),
                injection_site = record.injectionSite?.value,
                injection_side = record.injectionSide?.name,
                is_air_shot = if (record.isAirShot) 1L else 0L,
                updated_at_ms = record.updatedAtMs,
            )
        }
    }

    override fun observeVisibleDoses(): Flow<List<InsulinRecord>> = queries.selectVisibleDoses { id, insulinId,
        doseUnits, timestampUtcMs, utcOffsetSec, injectionSite, injectionSide, isAirShot, source, externalId,
        sourceRevision, updatedAtMs, _, _, rowCategory ->
        InsulinRecord(
            id = id,
            insulinId = insulinId,
            category = InsulinCategory.valueOf(rowCategory),
            dose = InsulinUnits(doseUnits),
            eventTime = EventTime(utcEpochMs = timestampUtcMs, utcOffsetSeconds = utcOffsetSec.toInt()),
            injectionSite = injectionSite?.let(::InjectionSite),
            injectionSide = injectionSide?.let(InjectionSide::valueOf),
            isAirShot = isAirShot != 0L,
            source = SourceId(source),
            externalId = externalId,
            updatedAtMs = updatedAtMs,
            sourceRevision = sourceRevision,
        )
    }.asFlow().mapToList(ioDispatcher)

    override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        queries.selectDosesFrom(fromUtcEpochMs) {
            id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec, injectionSite, injectionSide, isAirShot,
            source, externalId, sourceRevision, updatedAtMs, _, _, rowCategory ->
            InsulinRecord(
                id = id,
                insulinId = insulinId,
                category = InsulinCategory.valueOf(rowCategory),
                dose = InsulinUnits(doseUnits),
                eventTime = EventTime(utcEpochMs = timestampUtcMs, utcOffsetSeconds = utcOffsetSec.toInt()),
                injectionSite = injectionSite?.let(::InjectionSite),
                injectionSide = injectionSide?.let(InjectionSide::valueOf),
                isAirShot = isAirShot != 0L,
                source = SourceId(source),
                externalId = externalId,
                updatedAtMs = updatedAtMs,
                sourceRevision = sourceRevision,
            )
        }.asFlow().mapToList(ioDispatcher)

    override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> =
        queries.selectHasDosesBefore(utcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { counts -> counts.first() > 0L }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> {
        val query = filter.query.lowercase()
        val matchedInsulinIds = database.insulinCatalogQueries.selectAll()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows ->
                rows.filter { row -> row.name.lowercase().contains(query) }.map { row -> row.id }.toSet()
            }
        val matchedStoredSites = queries.selectDistinctSites()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { sites ->
                sites.filterNotNull().filter { site -> site.lowercase().contains(query) }.toSet()
            }
        return combine(matchedInsulinIds, matchedStoredSites) { insulinIds, storedSites ->
            insulinIds to (filter.matchedSites + storedSites)
        }.flatMapLatest { (insulinIds, sites) ->
            queries.selectSearchDoses(
                match_bolus = if (filter.matchBolus) 1L else 0L,
                match_basal = if (filter.matchBasal) 1L else 0L,
                matched_insulins = insulinIds.ifEmpty { setOf("") },
                matched_sites = sites.ifEmpty { setOf("") },
            ) { id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec, injectionSite, injectionSide,
                isAirShot, source, externalId, sourceRevision, updatedAtMs, _, _, rowCategory ->
                InsulinRecord(
                    id = id,
                    insulinId = insulinId,
                    category = InsulinCategory.valueOf(rowCategory),
                    dose = InsulinUnits(doseUnits),
                    eventTime = EventTime(utcEpochMs = timestampUtcMs, utcOffsetSeconds = utcOffsetSec.toInt()),
                    injectionSite = injectionSite?.let(::InjectionSite),
                    injectionSide = injectionSide?.let(InjectionSide::valueOf),
                    isAirShot = isAirShot != 0L,
                    source = SourceId(source),
                    externalId = externalId,
                    updatedAtMs = updatedAtMs,
                    sourceRevision = sourceRevision,
                )
            }.asFlow().mapToList(ioDispatcher)
        }
    }

    override suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord? = withContext(ioDispatcher) {
        queries.selectDuplicateInWindow(
            category = category.name,
            dose_units = dose.units,
            from_utc_ms = fromUtcEpochMs,
            to_utc_ms = toUtcEpochMs,
            anchor_utc_ms = anchorUtcEpochMs,
        ) { id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec, injectionSite, injectionSide,
            isAirShot, source, externalId, sourceRevision, updatedAtMs, _, _, rowCategory ->
            InsulinRecord(
                id = id,
                insulinId = insulinId,
                category = InsulinCategory.valueOf(rowCategory),
                dose = InsulinUnits(doseUnits),
                eventTime = EventTime(utcEpochMs = timestampUtcMs, utcOffsetSeconds = utcOffsetSec.toInt()),
                injectionSite = injectionSite?.let(::InjectionSite),
                injectionSide = injectionSide?.let(InjectionSide::valueOf),
                isAirShot = isAirShot != 0L,
                source = SourceId(source),
                externalId = externalId,
                updatedAtMs = updatedAtMs,
                sourceRevision = sourceRevision,
            )
        }.executeAsOneOrNull()
    }

    override suspend fun latestInsulinIdOf(category: InsulinCategory): String? = withContext(ioDispatcher) {
        queries.selectLatestInsulinIdOfCategory(category = category.name)
            .executeAsOneOrNull()
    }

    override suspend fun isInsulinUsed(insulinId: String): Boolean = withContext(ioDispatcher) {
        queries.countActiveDosesForInsulin(insulinId).executeAsOne() > 0L
    }
}
