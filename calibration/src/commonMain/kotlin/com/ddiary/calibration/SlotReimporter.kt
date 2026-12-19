package com.ddiary.calibration

import com.ddiary.common.TraceId
import com.ddiary.dataf.SensorReading
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.domain.glucose.GlucoseSourceEvent

/** The lens of one session's used checks; with none it shows the factory value unchanged. */
internal fun usedChecksLens(used: List<UsedCheck>): CalibrationLens =
    if (used.isEmpty()) IdentityCalibrationLens else MeterOffsetCalibrationLens(used)

/**
 * Re-imports the 5-minute slots whose shown value differs between two sets of used checks
 * (docs/specs/0010-calibration.md items 9-10). Only the range the changed checks can reach is read:
 * from 2 hours before the earliest changed check up to the first unchanged check after the latest
 * changed one, where the newest check alone decides; with none, up to the newest stored minute.
 */
internal class SlotReimporter(
    private val store: DirectSensorStore,
    private val entries: GlucoseEntryService,
    private val revisions: RevisionSource,
) {
    /** Throws `LevelFStorageException` or `DomainError.Storage`; the caller decides how to log. */
    suspend fun reimport(serial: String, oldUsed: List<UsedCheck>, newUsed: List<UsedCheck>, traceId: TraceId) {
        val kept = oldUsed.toSet() intersect newUsed.toSet()
        val changed = (oldUsed.toSet() - kept) + (newUsed.toSet() - kept)
        if (changed.isEmpty()) return
        val fromMs = changed.minOf { it.time.utcEpochMs } - FADE_MS
        val lastChangedMs = changed.maxOf { it.time.utcEpochMs }
        val untilMs = kept.map { it.time.utcEpochMs }.filter { it > lastChangedMs }.minOrNull()
            ?: ((store.readings.latest(serial)?.time?.utcEpochMs ?: return) + 1)
        val oldLens = usedChecksLens(oldUsed)
        val newLens = usedChecksLens(newUsed)
        val revision = revisions.next()
        val events = store.readings.readBetween(serial, fromMs, untilMs)
            .filter { it.sensorMinute % SLOT_MINUTES == 0 }
            .mapNotNull { slotEvent(serial, it, oldLens, newLens, revision) }
        if (events.isNotEmpty()) entries.importBatch(events, traceId)
    }

    /**
     * Re-imports every slot of the session from [fromMs] with the lens of [used]. It is the first pass of a
     * process for that session: what Level A shows is unknown (a fingerstick or the setting may have changed
     * while nothing ran), so nothing is compared. One session at most, so the work is bounded.
     */
    suspend fun reimportSession(serial: String, fromMs: Long, used: List<UsedCheck>, traceId: TraceId) {
        val untilMs = (store.readings.latest(serial)?.time?.utcEpochMs ?: return) + 1
        val lens = usedChecksLens(used)
        val revision = revisions.next()
        val events = store.readings.readBetween(serial, fromMs, untilMs)
            .filter { it.sensorMinute % SLOT_MINUTES == 0 }
            .map { directGlucoseEvent(serial, it, revision, lens.apply(it.factoryMgDl, it.time, serial)) }
        if (events.isNotEmpty()) entries.importBatch(events, traceId)
    }

    private fun slotEvent(
        serial: String,
        reading: SensorReading,
        oldLens: CalibrationLens,
        newLens: CalibrationLens,
        revision: Long,
    ): GlucoseSourceEvent.Active? {
        val shown = newLens.apply(reading.factoryMgDl, reading.time, serial)
        val before = oldLens.apply(reading.factoryMgDl, reading.time, serial)
        return if (shown == before) null else directGlucoseEvent(serial, reading, revision, shown)
    }

    private companion object {
        const val SLOT_MINUTES = 5
        const val FADE_MS = (MeterOffsetMethod.BACKWARD_FADE_HOURS * 3_600_000.0).toLong()
    }
}
