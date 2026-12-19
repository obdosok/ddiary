package com.ddiary.dataf

import com.ddiary.domain.EventTime
import kotlinx.coroutines.flow.Flow

/** Sensor sessions of the Level F database; storage failures throw [LevelFStorageException]. */
interface SensorSessionRepository {
    /**
     * Returns the session with [serial], creating it when missing. A new serial ends the open session
     * in the same transaction; a known serial is returned unchanged, so repeating a call never adds a
     * row, and an ended session is never reopened.
     */
    suspend fun startOrResume(serial: String, family: String, startedAt: EventTime): SensorSession

    /** Sets the state of [serial]; [UNKNOWN_SESSION][LevelFStorageException.Reason.UNKNOWN_SESSION] when missing. */
    suspend fun updateState(serial: String, state: String, at: EventTime)

    /** Ends [serial] at [at]; ending an already ended session keeps its first end time. */
    suspend fun end(serial: String, at: EventTime)

    /** The open session, or null when none is open; emits again on every change. */
    fun observeCurrent(): Flow<SensorSession?>

    suspend fun findBySerial(serial: String): SensorSession?
}
