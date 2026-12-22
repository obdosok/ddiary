package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.common.Clock
import com.ddiary.data.db.LevelADatabase
import com.ddiary.data.db.Nfc_pen
import com.ddiary.diary.PenRegistry
import com.ddiary.diary.RememberedPen
import com.ddiary.domain.SourceId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [PenRegistry] on the injected I/O dispatcher (ADR 0007;
 * docs/specs/0003-core-data.md item 5b). Reads hide soft-deleted pens; remembering a serial
 * (including a forgotten one) replaces model, insulin and last read and clears `deleted_at_ms`;
 * other writes affect active pens only. Every write stamps `updated_at_ms` from [clock].
 */
class SqlDelightPenRegistry(
    private val database: LevelADatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : PenRegistry {
    private val queries = database.nfcPenQueries

    override fun observePens(): Flow<List<RememberedPen>> =
        queries.selectActivePens().asFlow().mapToList(ioDispatcher).map { rows -> rows.map(::toPen) }

    override suspend fun find(serial: String): RememberedPen? = withContext(ioDispatcher) {
        queries.selectActiveBySerial(serial).executeAsOneOrNull()?.let(::toPen)
    }

    override suspend fun remember(pen: RememberedPen): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.insertOrReplace(
                serial = pen.serial,
                model = pen.model,
                insulin_id = pen.insulinId,
                last_read_utc_ms = pen.lastReadUtcMs,
                updated_at_ms = clock.nowUtcEpochMs(),
            )
        }
    }

    override suspend fun changeInsulin(serial: String, insulinId: String): Unit =
        withContext(ioDispatcher) {
            database.transaction {
                queries.changeInsulin(
                    insulin_id = insulinId,
                    updated_at_ms = clock.nowUtcEpochMs(),
                    serial = serial,
                )
            }
        }

    override suspend fun forget(serial: String): Unit = withContext(ioDispatcher) {
        val nowMs = clock.nowUtcEpochMs()
        database.transaction {
            queries.forget(deleted_at_ms = nowMs, updated_at_ms = nowMs, serial = serial)
        }
    }

    override suspend fun markRead(serial: String, utcMs: Long): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.markRead(
                last_read_utc_ms = utcMs,
                updated_at_ms = clock.nowUtcEpochMs(),
                serial = serial,
            )
        }
    }

    override suspend fun newestStoredCounters(): Map<String, Long> = withContext(ioDispatcher) {
        val remembered = queries.selectActivePens().executeAsList().mapTo(mutableSetOf()) { it.serial }
        database.insulinDoseQueries.selectExternalIdsOfSource(SourceId.NFC_PEN.value)
            .executeAsList()
            .mapNotNull(::penCounter)
            .filter { (serial, _) -> serial in remembered }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, counters) -> counters.max() }
    }

    /** Serial and counter of `"<serial>:<relative seconds>:<units>"` (spec 0004 section 2), or null. */
    private fun penCounter(externalId: String): Pair<String, Long>? {
        val head = externalId.substringBeforeLast(':', "")
        val serial = head.substringBeforeLast(':', "")
        val counter = head.substringAfterLast(':').toLongOrNull()?.takeIf { it >= 0 }
        val hasUnits = externalId.substringAfterLast(':').toDoubleOrNull() != null
        return counter?.takeIf { serial.isNotEmpty() && hasUnits }?.let { serial to it }
    }

    private fun toPen(row: Nfc_pen): RememberedPen = RememberedPen(
        serial = row.serial,
        model = row.model,
        insulinId = row.insulin_id,
        lastReadUtcMs = row.last_read_utc_ms,
    )
}
