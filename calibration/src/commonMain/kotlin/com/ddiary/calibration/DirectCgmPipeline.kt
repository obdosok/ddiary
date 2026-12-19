package com.ddiary.calibration

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.SensorReading
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent

/**
 * Direct CGM pipeline (docs/specs/0010-calibration.md; ADR 0011 Sections 2-3): every minute goes to
 * `:data-f`, then each stored sensor minute divisible by 5 goes through the lens to Level A.
 * Failures never reach the caller, so the next minute still flows; each is logged once, without
 * values or serials.
 *
 * The Level A value comes from the stored minute, not from the incoming one, so the origin priority
 * of `:data-f` also decides what Level A shows. `sourceRevision` is the import time in epoch
 * milliseconds: a later import of the same slot always replaces the earlier one, which is what the
 * meter lens needs when it re-imports a slot (spec 0010 item 9).
 */
class DirectCgmPipeline(
    private val store: DirectSensorStore,
    private val entries: GlucoseEntryService,
    private val lens: CalibrationLens,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun onSessionStarted(start: DirectSessionStart) {
        val traceId = TraceId(idGenerator.nextId())
        try {
            store.sessions.startOrResume(start.serial, start.family, start.startedAt)
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, SESSION_STORE_FAILED, failure)
        }
    }

    suspend fun onMinutes(minutes: List<DirectMinute>) {
        val traceId = TraceId(idGenerator.nextId())
        for ((serial, group) in minutes.groupBy { it.serial }) {
            val slots = storeMinutes(traceId, serial, group) ?: continue
            importSlots(traceId, serial, slots)
        }
    }

    private suspend fun storeMinutes(traceId: TraceId, serial: String, group: List<DirectMinute>): List<DirectMinute>? =
        try {
            store.readings.upsertAll(
                serial,
                group.map { SensorReading(it.sensorMinute, it.time, it.factoryMgDl, it.origin) },
            )
            group.filter { it.sensorMinute % SLOT_MINUTES == 0 }
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, READING_STORE_FAILED, failure)
            null
        }

    private suspend fun importSlots(traceId: TraceId, serial: String, slots: List<DirectMinute>) {
        if (slots.isEmpty()) return
        val revision = clock.nowUtcEpochMs()
        try {
            val events = slots.mapNotNull { slot -> storedSlot(serial, slot)?.let { toEvent(serial, it, revision) } }
            if (events.isNotEmpty()) entries.importBatch(events, traceId)
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, READING_STORE_FAILED, failure)
        } catch (_: DomainError.Storage) {
            // GlucoseEntryService has already logged this failure with the same trace id.
        }
    }

    private suspend fun storedSlot(serial: String, slot: DirectMinute): SensorReading? =
        store.readings.readBetween(serial, slot.time.utcEpochMs, slot.time.utcEpochMs + 1)
            .firstOrNull { it.sensorMinute == slot.sensorMinute }

    private fun toEvent(serial: String, stored: SensorReading, revision: Long) = GlucoseSourceEvent.Active(
        source = SourceId.CGM_DIRECT,
        externalId = "libre2:$serial:${stored.sensorMinute}",
        sourceRevision = revision,
        eventTime = stored.time,
        mgDl = lens.apply(stored.factoryMgDl, stored.time),
    )

    private fun logFailure(traceId: TraceId, code: LogEventCode, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = code,
                error = RedactedError.from(failure),
            ),
        )
    }

    private companion object {
        const val SLOT_MINUTES = 5
        val SESSION_STORE_FAILED = LogEventCode("calibration.session_store_failed")
        val READING_STORE_FAILED = LogEventCode("calibration.reading_store_failed")
    }
}
