package com.ddiary.dataf

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ddiary.common.IdGenerator
import com.ddiary.dataf.db.LevelFDatabase
import com.ddiary.dataf.db.Sensor_session
import com.ddiary.domain.EventTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** SQLDelight adapter for [SensorSessionRepository] (docs/specs/0009-data-f.md). */
class SqlDelightSensorSessionRepository(
    private val database: LevelFDatabase,
    private val ids: IdGenerator,
    private val ioDispatcher: CoroutineDispatcher,
) : SensorSessionRepository {
    private val queries = database.sensorSessionQueries

    override suspend fun startOrResume(serial: String, family: String, startedAt: EventTime): SensorSession =
        withContext(ioDispatcher) {
            storageCall {
                database.transactionWithResult {
                    queries.selectBySerial(serial).executeAsOneOrNull()?.toSession() ?: run {
                        queries.endOpen(startedAt.utcEpochMs)
                        val id = ids.nextId()
                        queries.insert(
                            id = id,
                            serial = serial,
                            family = family,
                            started_at_ms = startedAt.utcEpochMs,
                            state = INITIAL_STATE,
                            utc_offset_sec = startedAt.utcOffsetSeconds.toLong(),
                            updated_at_ms = startedAt.utcEpochMs,
                        )
                        queries.selectBySerial(serial).executeAsOne().toSession()
                    }
                }
            }
        }

    override suspend fun updateState(serial: String, state: String, at: EventTime) {
        withContext(ioDispatcher) {
            storageCall {
                database.transaction {
                    requireSession(serial)
                    queries.updateState(state, at.utcEpochMs, serial)
                }
            }
        }
    }

    override suspend fun end(serial: String, at: EventTime) {
        withContext(ioDispatcher) {
            storageCall {
                database.transaction {
                    requireSession(serial)
                    queries.end(at.utcEpochMs, serial)
                }
            }
        }
    }

    override fun observeCurrent(): Flow<SensorSession?> =
        queries.selectOpen().asFlow().mapToOneOrNull(ioDispatcher).map { it?.toSession() }.wrapStorageFailures()

    override suspend fun findBySerial(serial: String): SensorSession? =
        withContext(ioDispatcher) {
            storageCall { queries.selectBySerial(serial).executeAsOneOrNull()?.toSession() }
        }

    private fun requireSession(serial: String) {
        if (queries.selectBySerial(serial).executeAsOneOrNull() == null) {
            throw LevelFStorageException(LevelFStorageException.Reason.UNKNOWN_SESSION)
        }
    }

    private fun Sensor_session.toSession(): SensorSession =
        SensorSession(
            id = id,
            serial = serial,
            family = family,
            startedAt = EventTime(started_at_ms, utc_offset_sec.toInt()),
            endedAtMs = ended_at_ms,
            state = state,
            updatedAtMs = updated_at_ms,
        )

    private companion object {
        const val INITIAL_STATE = "started"
    }
}
