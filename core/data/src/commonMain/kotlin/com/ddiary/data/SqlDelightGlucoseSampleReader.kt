package com.ddiary.data

import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.GlucoseSampleReadRepository
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [GlucoseSampleReadRepository]: one slim, non-manual, standard-visible read on the
 * injected I/O dispatcher (docs/specs/0003-core-data.md, period sample query).
 */
internal class SqlDelightGlucoseSampleReader(
    database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GlucoseSampleReadRepository {
    private val queries = database.glucoseReadingQueries

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = withContext(ioDispatcher) {
        queries.selectAutomaticSamplesBetween(fromUtcEpochMs, toUtcEpochMs).executeAsList().map { row ->
            GlucoseSample(
                utcEpochMs = row.timestamp_utc_ms,
                utcOffsetSec = row.utc_offset_sec.toInt(),
                value = GlucoseValue.fromMgDl(row.mg_dl),
                status = GlucosePlausibilityStatus.valueOf(row.plausibility_status),
            )
        }
    }
}
