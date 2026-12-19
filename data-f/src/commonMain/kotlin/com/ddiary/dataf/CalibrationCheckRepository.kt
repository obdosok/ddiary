package com.ddiary.dataf

import kotlinx.coroutines.flow.Flow

/** Calibration checks of the Level F database; storage failures throw [LevelFStorageException]. */
interface CalibrationCheckRepository {
    /** Stores [check] keyed by its glucose record, replacing any earlier check of that record. */
    suspend fun upsert(check: CalibrationCheck)

    /**
     * Sets the exclusion of [glucoseRecordId]; [UNKNOWN_CHECK][LevelFStorageException.Reason.UNKNOWN_CHECK]
     * when missing.
     */
    suspend fun setExcluded(glucoseRecordId: String, excluded: Boolean)

    /** The checks of [sessionId] ordered by check time; emits again on every change. */
    fun observeSession(sessionId: String): Flow<List<CalibrationCheck>>

    /** Removes the check of [glucoseRecordId]; a missing check is a no-op. */
    suspend fun deleteByRecord(glucoseRecordId: String)
}
