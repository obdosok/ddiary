package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.AirShotWindow
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.domain.insulin.PenScan
import com.ddiary.domain.insulin.detectAirShots
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/**
 * NFC pen scan import (`importPenScan`, docs/specs/0004-diary.md section 2), kept apart from
 * `InsulinEntryService`, whose constructor is at the parameter limit. Remembered pens only: the
 * pen's insulin and the default site, air-shot flags from the stored window, a skip for doses
 * already in the diary, and one `importBatch` transaction.
 */
class PenScanImporter(
    private val repository: InsulinRepository,
    private val catalogRepository: InsulinCatalogRepository,
    private val penPorts: PenImportPorts,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun importPenScan(scan: PenScan, window: PenImportWindow?, traceId: TraceId): PenImportResult {
        val pen = persist(traceId) { penPorts.penRegistry.find(scan.serial) }
            ?: return PenImportResult.NewPen(scan.model, scan.serial, scan.readings.size)
        val entries = persist(traceId) { catalogRepository.observeEntries().first() }
        val category = (
            entries.firstOrNull { it.id == pen.insulinId }
                ?: throw DomainError.Validation(DomainError.Field.INSULIN_ID)
            ).category
        val settings = penPorts.settingsRepository
        val site = persist(traceId) { settings.observeDefaultInjectionSite().first() }
        val airShotWindow = persist(traceId) {
            AirShotWindow.fromMinutes(settings.observeAirShotWindowMinutes().first())
        } ?: AirShotWindow.DEFAULT
        val now = clock.nowUtcEpochMs()
        val airShots = detectAirShots(scan.readings, airShotWindow)
        val eligible = scan.readings.indices.filter { isImportable(scan.readings[it], window, now) }
        val range = companionRange(eligible.map { scan.readings[it] })
        val doses = persist(traceId) {
            range?.let { repository.observeDosesBetween(it.first, it.last + 1).first() }.orEmpty()
        }
        val companions = doses.filter { it.category == category && !it.isAirShot && it.source != SourceId.NFC_PEN }
        val context = PenRecordContext(scan.serial, pen.insulinId, category, site, now)
        val alreadyInDiary = mutableListOf<PenAlreadyInDiary>()
        val records = mutableListOf<InsulinRecord>()
        for (index in eligible) {
            val reading = scan.readings[index]
            val match = companions.firstOrNull { matchesCompanion(it, reading) }
            if (match != null) {
                alreadyInDiary += PenAlreadyInDiary(reading.eventTime, reading.units, match.source)
            } else {
                records += penRecord(context, reading, airShots[index])
            }
        }
        val written = writePenRecords(records, traceId)
        persist(traceId) { penPorts.penRegistry.markRead(scan.serial, now) }
        return PenImportResult.Imported(
            newRecords = written.newRecords,
            alreadyInDiary = alreadyInDiary.sortedBy { it.eventTime.utcEpochMs },
            ignored = written.ignored,
            skipped = scan.readings.size - eligible.size,
        )
    }

    // A pen reading later than now is skipped at once, unlike the 60 s skew the companion path
    // tolerates (docs/specs/0004-diary.md section 2).
    private fun isImportable(reading: PenDoseReading, window: PenImportWindow?, now: Long): Boolean {
        val time = reading.eventTime.utcEpochMs
        val oldest = if (window == PenImportWindow.LAST_7_DAYS) now - SEVEN_DAYS_MS else Long.MIN_VALUE
        return reading.units.units > 0.0 && time <= now && time >= oldest
    }

    private fun companionRange(readings: List<PenDoseReading>): LongRange? {
        val times = readings.map { it.eventTime.utcEpochMs }
        return if (times.isEmpty()) null else (times.min() - COMPANION_WINDOW_MS)..(times.max() + COMPANION_WINDOW_MS)
    }

    private fun matchesCompanion(dose: InsulinRecord, reading: PenDoseReading): Boolean =
        abs(dose.dose.units - reading.units.units) <= COMPANION_UNITS_TOLERANCE &&
            abs(dose.eventTime.utcEpochMs - reading.eventTime.utcEpochMs) <= COMPANION_WINDOW_MS

    private fun penRecord(context: PenRecordContext, reading: PenDoseReading, isAirShot: Boolean) = InsulinRecord(
        id = idGenerator.nextId(),
        insulinId = context.insulinId,
        category = context.category,
        dose = reading.units,
        eventTime = reading.eventTime,
        injectionSite = context.site,
        injectionSide = null,
        isAirShot = isAirShot,
        source = SourceId.NFC_PEN,
        externalId = "${context.serial}:${reading.relativeSeconds}:${reading.units.units}",
        updatedAtMs = context.now,
    )

    private suspend fun writePenRecords(records: List<InsulinRecord>, traceId: TraceId): WrittenPenRecords {
        val result = if (records.isEmpty()) {
            null
        } else {
            persist(traceId) { repository.importBatch(records.map { InsulinImportWrite.Active(it) }) }
        }
        val newRecords = if ((result?.written ?: 0) == 0) {
            emptyList()
        } else {
            // Repeats and user-deleted pen doses keep their stored row, so only new records come
            // back under the ids generated here (docs/specs/0004-diary.md section 2).
            val from = records.minOf { it.eventTime.utcEpochMs }
            val to = records.maxOf { it.eventTime.utcEpochMs } + 1
            val stored = persist(traceId) { repository.observeDosesBetween(from, to).first() }.map { it.id }.toSet()
            records.filter { it.id in stored }
        }
        return WrittenPenRecords(newRecords, result?.ignored ?: 0)
    }

    private suspend fun <T> persist(traceId: TraceId, action: suspend () -> T): T =
        persistInsulinWrite(traceId, clock, logger, action)

    private data class PenRecordContext(
        val serial: String,
        val insulinId: String,
        val category: InsulinCategory,
        val site: InjectionSite?,
        val now: Long,
    )

    private data class WrittenPenRecords(val newRecords: List<InsulinRecord>, val ignored: Int)

    private companion object {
        const val COMPANION_WINDOW_MS = 3L * 60L * 1_000L
        const val COMPANION_UNITS_TOLERANCE = 0.05 + 1e-9
        const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1_000L
    }
}
