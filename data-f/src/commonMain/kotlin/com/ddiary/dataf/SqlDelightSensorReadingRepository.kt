package com.ddiary.dataf

import com.ddiary.common.Clock
import com.ddiary.dataf.db.LevelFDatabase
import com.ddiary.dataf.db.Sensor_reading
import com.ddiary.domain.EventTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** SQLDelight adapter for [SensorReadingRepository] (docs/specs/0009-data-f.md). */
class SqlDelightSensorReadingRepository(
    private val database: LevelFDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : SensorReadingRepository {
    private val readingQueries = database.sensorReadingQueries
    private val sessionQueries = database.sensorSessionQueries

    override suspend fun upsertAll(serial: String, readings: List<SensorReading>) {
        withContext(ioDispatcher) {
            storageCall {
                database.transaction {
                    val sessionId = sessionId(serial)
                    val nowMs = clock.nowUtcEpochMs()
                    readings.forEach { reading ->
                        val time = reading.time
                        readingQueries.insertIfMissing(
                            session_id = sessionId,
                            sensor_minute = reading.sensorMinute.toLong(),
                            timestamp_utc_ms = time.utcEpochMs,
                            utc_offset_sec = time.utcOffsetSeconds.toLong(),
                            factory_mg_dl = reading.factoryMgDl,
                            origin = reading.origin.code,
                            updated_at_ms = nowMs,
                        )
                        readingQueries.overwriteIfHigherOrigin(
                            session_id = sessionId,
                            sensor_minute = reading.sensorMinute.toLong(),
                            timestamp_utc_ms = time.utcEpochMs,
                            utc_offset_sec = time.utcOffsetSeconds.toLong(),
                            factory_mg_dl = reading.factoryMgDl,
                            origin = reading.origin.code,
                            updated_at_ms = nowMs,
                        )
                    }
                }
            }
        }
    }

    override suspend fun readBetween(serial: String, fromUtcMs: Long, toUtcMs: Long): List<SensorReading> =
        withContext(ioDispatcher) {
            storageCall {
                val sessionId = sessionQueries.selectBySerial(serial).executeAsOneOrNull()?.id
                if (sessionId == null) {
                    emptyList()
                } else {
                    readingQueries.selectBetween(sessionId, fromUtcMs, toUtcMs).executeAsList().map { it.toReading() }
                }
            }
        }

    override suspend fun latest(serial: String): SensorReading? =
        withContext(ioDispatcher) {
            storageCall {
                sessionQueries.selectBySerial(serial).executeAsOneOrNull()?.id?.let { sessionId ->
                    readingQueries.selectLatest(sessionId).executeAsOneOrNull()?.toReading()
                }
            }
        }

    private fun sessionId(serial: String): String =
        sessionQueries.selectBySerial(serial).executeAsOneOrNull()?.id
            ?: throw LevelFStorageException(LevelFStorageException.Reason.UNKNOWN_SESSION)

    private fun Sensor_reading.toReading(): SensorReading =
        SensorReading(
            sensorMinute = sensor_minute.toInt(),
            time = EventTime(timestamp_utc_ms, utc_offset_sec.toInt()),
            factoryMgDl = factory_mg_dl,
            origin = ReadingOrigin.fromCode(origin),
        )
}
