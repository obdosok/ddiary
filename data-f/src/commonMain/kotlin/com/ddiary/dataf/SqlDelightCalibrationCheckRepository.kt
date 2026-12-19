package com.ddiary.dataf

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.common.Clock
import com.ddiary.dataf.db.Calibration_check
import com.ddiary.dataf.db.LevelFDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** SQLDelight adapter for [CalibrationCheckRepository] (docs/specs/0009-data-f.md item 3a). */
class SqlDelightCalibrationCheckRepository(
    private val database: LevelFDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : CalibrationCheckRepository {
    private val queries = database.calibrationCheckQueries

    override suspend fun upsert(check: CalibrationCheck) {
        withContext(ioDispatcher) {
            storageCall { write(check, check.excluded) }
        }
    }

    override suspend fun upsertKeepingExclusion(check: CalibrationCheck) {
        withContext(ioDispatcher) {
            storageCall {
                database.transaction {
                    val stored = queries.selectByRecord(check.glucoseRecordId).executeAsOneOrNull()
                    write(check, stored?.let { it.excluded == 1L } ?: check.excluded)
                }
            }
        }
    }

    private fun write(check: CalibrationCheck, excluded: Boolean) {
        queries.upsert(
            glucose_record_id = check.glucoseRecordId,
            session_id = check.sessionId,
            checked_at_ms = check.checkedAtMs,
            meter_mg_dl = check.meterMgDl,
            factory_mg_dl = check.factoryMgDl,
            rate_mg_dl_per_min = check.rateMgDlPerMin,
            verdict = check.verdict.code,
            excluded = excluded.toFlag(),
            offset_mg_dl = check.offsetMgDl,
            method_version = check.methodVersion.toLong(),
            updated_at_ms = clock.nowUtcEpochMs(),
        )
    }

    override suspend fun setExcluded(glucoseRecordId: String, excluded: Boolean) {
        withContext(ioDispatcher) {
            storageCall {
                database.transaction {
                    if (queries.selectByRecord(glucoseRecordId).executeAsOneOrNull() == null) {
                        throw LevelFStorageException(LevelFStorageException.Reason.UNKNOWN_CHECK)
                    }
                    queries.setExcluded(
                        excluded = excluded.toFlag(),
                        updated_at_ms = clock.nowUtcEpochMs(),
                        glucose_record_id = glucoseRecordId,
                    )
                }
            }
        }
    }

    override fun observeSession(sessionId: String): Flow<List<CalibrationCheck>> =
        queries.selectBySession(sessionId).asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toCheck() } }
            .wrapStorageFailures()

    override suspend fun deleteByRecord(glucoseRecordId: String) {
        withContext(ioDispatcher) {
            storageCall { queries.deleteByRecord(glucoseRecordId) }
        }
    }

    private fun Boolean.toFlag(): Long = if (this) 1L else 0L

    private fun Calibration_check.toCheck(): CalibrationCheck =
        CalibrationCheck(
            glucoseRecordId = glucose_record_id,
            sessionId = session_id,
            checkedAtMs = checked_at_ms,
            meterMgDl = meter_mg_dl,
            factoryMgDl = factory_mg_dl,
            rateMgDlPerMin = rate_mg_dl_per_min,
            verdict = CheckVerdict.fromCode(verdict),
            excluded = excluded == 1L,
            offsetMgDl = offset_mg_dl,
            methodVersion = method_version.toInt(),
        )
}
