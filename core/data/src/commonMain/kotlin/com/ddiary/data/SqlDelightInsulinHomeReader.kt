package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinHomeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow

/**
 * SQLDelight adapter for [InsulinHomeReadRepository]; runs on the injected I/O dispatcher and keeps
 * the active, non-air-shot visibility contract (docs/specs/0003-core-data.md).
 */
internal class SqlDelightInsulinHomeReader(
    database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : InsulinHomeReadRepository {
    private val queries = database.insulinDoseQueries

    override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> =
        queries.selectLatestVisibleDoses(limit) { id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec,
            injectionSite, injectionSide, isAirShot, source, externalId, sourceRevision, updatedAtMs, _, _,
            rowCategory ->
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

    override fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?> =
        queries.selectLatestVisibleBolusDose { id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec,
            injectionSite, injectionSide, isAirShot, source, externalId, sourceRevision, updatedAtMs, _, _,
            rowCategory ->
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
        }.asFlow().mapToOneOrNull(ioDispatcher)

    override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        queries.selectVisibleDosesSince(fromUtcEpochMs) { id, insulinId, doseUnits, timestampUtcMs, utcOffsetSec,
            injectionSite, injectionSide, isAirShot, source, externalId, sourceRevision, updatedAtMs, _, _,
            rowCategory ->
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
