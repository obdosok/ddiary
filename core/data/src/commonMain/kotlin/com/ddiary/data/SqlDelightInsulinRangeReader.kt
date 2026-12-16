package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.InsulinRangeReadRepository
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
 * SQLDelight adapter for [InsulinRangeReadRepository]; runs on the injected I/O dispatcher and
 * keeps the same visibility and ordering as `observeDosesFrom` (docs/specs/0003-core-data.md).
 */
internal class SqlDelightInsulinRangeReader(
    database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : InsulinRangeReadRepository {
    private val queries = database.insulinDoseQueries

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> =
        queries.selectDosesBetween(from_utc_ms = fromUtcEpochMs, to_utc_ms = toUtcEpochMs) {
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
}
