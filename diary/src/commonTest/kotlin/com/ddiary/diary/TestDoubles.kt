package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal class FakeGlucoseRepository : GlucoseRepository {
    val saved = mutableListOf<GlucoseReading>()
    val updated = mutableListOf<GlucoseReading>()
    val importBatches = mutableListOf<List<GlucoseImportWrite>>()
    val deletedIds = mutableSetOf<String>()
    val userDeletedIds = mutableSetOf<String>()
    val softDeleteCalls = mutableListOf<Pair<String, Long>>()
    val restoreCalls = mutableListOf<String>()
    var failure: Throwable? = null
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    private val auditReadings = MutableStateFlow<List<GlucoseReading>>(emptyList())
    private val deletedRevision = MutableStateFlow(0)

    override suspend fun save(reading: GlucoseReading) {
        failure?.let { throw it }
        saved += reading
        readings.value = readings.value + reading
        auditReadings.value = auditReadings.value + reading
    }

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult {
        failure?.let { throw it }
        importBatches += writes
        var written = 0
        var ignored = 0
        for (write in writes) {
            val applied = when (write) {
                is GlucoseImportWrite.Active -> applyImportedReading(write.reading)
                is GlucoseImportWrite.Deleted -> applyImportedDeletion(write)
            }
            if (applied) written++ else ignored++
        }
        return GlucoseImportWriteResult(written = written, ignored = ignored)
    }

    private fun applyImportedReading(reading: GlucoseReading): Boolean {
        val existing = auditReadings.value.lastOrNull {
            it.source == reading.source && reading.externalId != null && it.externalId == reading.externalId
        }
        return if (existing == null) {
            saved += reading
            auditReadings.value = auditReadings.value + reading
            readings.value = readings.value + reading
            true
        } else {
            applyImportedRevision(existing, reading)
        }
    }

    private fun applyImportedRevision(existing: GlucoseReading, reading: GlucoseReading): Boolean {
        val revision = reading.sourceRevision
        val ignored = existing.id in userDeletedIds ||
            revision == null ||
            (existing.sourceRevision != null && revision <= existing.sourceRevision)
        return if (ignored) {
            false
        } else {
            val updatedReading = reading.copy(id = existing.id)
            updated += updatedReading
            auditReadings.value = auditReadings.value.map { if (it.id == existing.id) updatedReading else it }
            deletedIds -= existing.id
            replaceActiveReading(updatedReading)
            deletedRevision.value += 1
            true
        }
    }

    private fun replaceActiveReading(updatedReading: GlucoseReading) {
        val currentlyActive = readings.value.any { it.id == updatedReading.id }
        readings.value = if (currentlyActive) {
            readings.value.map { if (it.id == updatedReading.id) updatedReading else it }
        } else {
            readings.value + updatedReading
        }
    }

    private fun applyImportedDeletion(write: GlucoseImportWrite.Deleted): Boolean {
        val existing = auditReadings.value.lastOrNull {
            it.source == write.source && it.externalId == write.externalId
        }
        return if (existing == null) false else applyDeletionTo(existing, write)
    }

    private fun applyDeletionTo(existing: GlucoseReading, write: GlucoseImportWrite.Deleted): Boolean {
        val revision = write.sourceRevision
        val ignored = existing.id in userDeletedIds ||
            revision == null ||
            (existing.sourceRevision != null && revision <= existing.sourceRevision)
        return if (ignored) {
            false
        } else {
            val updatedExisting = existing.copy(
                sourceRevision = revision,
                updatedAtMs = write.updatedAtMs,
            )
            auditReadings.value = auditReadings.value.map {
                if (it.id == existing.id) updatedExisting else it
            }
            deletedIds += existing.id
            readings.value = readings.value.filterNot { it.id == existing.id }
            deletedRevision.value += 1
            true
        }
    }

    override suspend fun findActiveById(id: String): GlucoseReading? =
        readings.value.lastOrNull { it.id == id && it.id !in deletedIds }

    override suspend fun update(reading: GlucoseReading) {
        failure?.let { throw it }
        updated += reading
        readings.value = readings.value.map { if (it.id == reading.id) reading else it }
        auditReadings.value = auditReadings.value.map { if (it.id == reading.id) reading else it }
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        softDeleteCalls += id to deletedAtMs
        if (id in deletedIds || readings.value.none { it.id == id }) return false
        deletedIds += id
        userDeletedIds += id
        deletedRevision.value += 1
        return true
    }

    override suspend fun restore(id: String): Boolean {
        failure?.let { throw it }
        restoreCalls += id
        if (id !in deletedIds) return false
        deletedIds -= id
        userDeletedIds -= id
        deletedRevision.value += 1
        return true
    }

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = readings.value
        .filter {
            it.id !in deletedIds &&
                it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value.mgDl, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter { it.id !in deletedIds && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
        }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = auditReadings.asStateFlow()

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }
        }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.source == SourceId.MANUAL &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeLatestReading(): Flow<GlucoseReading?> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
            }.maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
        combine(readings, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.source == SourceId.MANUAL
            }
                .sortedWith(
                    compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
        combine(readings, deletedRevision) { list, _ ->
            list.any {
                it.id !in deletedIds &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    (source == null || it.source == source) &&
                    it.eventTime.utcEpochMs < utcEpochMs
            }
        }

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        if (!filter.matchGlucose) {
            flowOf(emptyList())
        } else {
            combine(readings, deletedRevision) { list, _ ->
                list.filter {
                    it.source == source && it.id !in deletedIds && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
                }
            }
        }

    fun emit(readings: List<GlucoseReading>) {
        this.readings.value = readings
        auditReadings.value = readings
    }
}

internal class FixedGlucoseRepository(
    private val readings: List<GlucoseReading>,
    private val auditReadings: List<GlucoseReading> = readings,
) : GlucoseRepository {
    override suspend fun save(reading: GlucoseReading) = Unit

    override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult =
        GlucoseImportWriteResult(written = 0, ignored = 0)

    override suspend fun findActiveById(id: String): GlucoseReading? = null

    override suspend fun update(reading: GlucoseReading) = Unit

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false

    override suspend fun readAutomaticSamplesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): List<GlucoseSample> = readings
        .filter {
            it.source != SourceId.MANUAL &&
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }
        .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value.mgDl, it.status) }

    override fun observeReadings(): Flow<List<GlucoseReading>> = flowOf(readings)

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = flowOf(auditReadings)

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = flowOf(
        readings.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs },
    )

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = flowOf(
        readings
            .filter {
                it.source == SourceId.MANUAL &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }
            .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
    )

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> = flowOf(
        readings.filter {
            it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                it.eventTime.utcEpochMs < toUtcEpochMs
        }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
    )

    override fun observeLatestReading(): Flow<GlucoseReading?> = flowOf(
        readings
            .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
            .maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
    )

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> = flowOf(
        readings
            .filter {
                it.source == SourceId.MANUAL && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
            }
            .sortedWith(compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id })
            .take(limit.toInt()),
    )

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> = flowOf(
        readings.any {
            it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                (source == null || it.source == source) &&
                it.eventTime.utcEpochMs < utcEpochMs
        },
    )

    override fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>> =
        flowOf(
            if (filter.matchGlucose) {
                readings.filter { it.source == source && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
            } else {
                emptyList()
            },
        )
}

internal class FakeInsulinRepository : InsulinRepository {
    val saved = mutableListOf<InsulinRecord>()
    val updated = mutableListOf<InsulinRecord>()
    val importBatches = mutableListOf<List<InsulinImportWrite>>()
    val existing = mutableListOf<InsulinRecord>()
    val deletedIds = mutableSetOf<String>()
    val userDeletedIds = mutableSetOf<String>()
    val softDeleteCalls = mutableListOf<Pair<String, Long>>()
    val restoreCalls = mutableListOf<String>()
    val latestByCategory = mutableMapOf<InsulinCategory, String>()
    val latestRequests = mutableListOf<InsulinCategory>()
    val usedInsulinIds = mutableSetOf<String>()
    var usageFailure: Throwable? = null
    var latestFailure: Throwable? = null
    var duplicateChecks = 0
    var failure: Throwable? = null
    private val visibleDoses = MutableStateFlow<List<InsulinRecord>>(emptyList())
    private val deletedRevision = MutableStateFlow(0)

    override suspend fun save(record: InsulinRecord) {
        failure?.let { throw it }
        saved += record
        visibleDoses.value = visibleDoses.value + record
    }

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult {
        failure?.let { throw it }
        importBatches += writes
        var written = 0
        var ignored = 0
        for (write in writes) {
            val applied = when (write) {
                is InsulinImportWrite.Active -> applyImportedRecord(write.record)
                is InsulinImportWrite.Deleted -> applyImportedDeletion(write)
            }
            if (applied) written++ else ignored++
        }
        return InsulinImportWriteResult(written = written, ignored = ignored)
    }

    private fun allRecords(): List<InsulinRecord> =
        (existing + saved + updated + visibleDoses.value).reversed().distinctBy { it.id }.reversed()

    private fun applyImportedRecord(record: InsulinRecord): Boolean {
        val existingRecord = allRecords().lastOrNull {
            it.source == record.source && record.externalId != null && it.externalId == record.externalId
        }
        return if (existingRecord == null) {
            saved += record
            visibleDoses.value = visibleDoses.value + record
            deletedRevision.value += 1
            true
        } else {
            applyImportedRevision(existingRecord, record)
        }
    }

    private fun applyImportedRevision(existingRecord: InsulinRecord, record: InsulinRecord): Boolean {
        val revision = record.sourceRevision
        val ignored = existingRecord.id in userDeletedIds ||
            revision == null ||
            (existingRecord.sourceRevision != null && revision <= existingRecord.sourceRevision)
        return if (ignored) {
            false
        } else {
            val updatedRecord = record.copy(id = existingRecord.id)
            updated += updatedRecord
            visibleDoses.value = visibleDoses.value.map {
                if (it.id == existingRecord.id) updatedRecord else it
            }
            deletedIds -= existingRecord.id
            deletedRevision.value += 1
            true
        }
    }

    private fun applyImportedDeletion(write: InsulinImportWrite.Deleted): Boolean {
        val existingRecord = allRecords().lastOrNull {
            it.source == write.source && it.externalId == write.externalId
        } ?: return false
        val revision = write.sourceRevision
        val ignored = existingRecord.id in userDeletedIds ||
            revision == null ||
            (existingRecord.sourceRevision != null && revision <= existingRecord.sourceRevision)
        return if (ignored) {
            false
        } else {
            val updatedRecord = existingRecord.copy(
                sourceRevision = revision,
                updatedAtMs = write.updatedAtMs,
            )
            visibleDoses.value = visibleDoses.value.map {
                if (it.id == existingRecord.id) updatedRecord else it
            }
            deletedIds += existingRecord.id
            deletedRevision.value += 1
            true
        }
    }

    override suspend fun findActiveById(id: String): InsulinRecord? =
        allRecords().lastOrNull { it.id == id && it.id !in deletedIds }

    override suspend fun update(record: InsulinRecord) {
        failure?.let { throw it }
        updated += record
        visibleDoses.value = visibleDoses.value.map { if (it.id == record.id) record else it }
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        softDeleteCalls += id to deletedAtMs
        if (id in deletedIds || allRecords().none { it.id == id }) return false
        deletedIds += id
        userDeletedIds += id
        deletedRevision.value += 1
        return true
    }

    override suspend fun restore(id: String): Boolean {
        failure?.let { throw it }
        restoreCalls += id
        if (id !in deletedIds) return false
        deletedIds -= id
        userDeletedIds -= id
        deletedRevision.value += 1
        return true
    }

    override fun observeVisibleDoses(): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter { it.id !in deletedIds }
        }

    override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter { it.id !in deletedIds && it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter { it.id !in deletedIds && !it.isAirShot }
                .sortedWith(
                    compareByDescending<InsulinRecord> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }

    override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter {
                it.id !in deletedIds && !it.isAirShot && it.eventTime.utcEpochMs >= fromUtcEpochMs
            }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.any { it.id !in deletedIds && it.eventTime.utcEpochMs < utcEpochMs }
        }

    override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedRevision) { list, _ ->
            list.filter { record ->
                val site = record.injectionSite?.value
                record.id !in deletedIds && (
                    (record.category == InsulinCategory.BOLUS && filter.matchBolus) ||
                        (record.category == InsulinCategory.BASAL && filter.matchBasal) ||
                        insulinName(record.insulinId).contains(filter.query) ||
                        site != null && (site.contains(filter.query) || site in filter.matchedSites)
                    )
            }
        }

    private fun insulinName(id: String): String = when (id) {
        "fiasp" -> "fiasp"
        "lantus" -> "lantus"
        else -> id.lowercase()
    }

    fun emitDoses(records: List<InsulinRecord>) {
        visibleDoses.value = records
    }

    override suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord? {
        duplicateChecks++
        return (existing + saved)
            .filter { record ->
                record.id !in deletedIds &&
                    record.category == category &&
                    record.dose == dose &&
                    record.source in setOf(SourceId.MANUAL, SourceId.NFC_PEN) &&
                    record.eventTime.utcEpochMs in fromUtcEpochMs..toUtcEpochMs
            }
            .minWithOrNull(
                compareBy<InsulinRecord> { abs(it.eventTime.utcEpochMs - anchorUtcEpochMs) }
                    .thenBy { it.eventTime.utcEpochMs }
                    .thenBy { it.id },
            )
    }

    override suspend fun latestInsulinIdOf(category: InsulinCategory): String? {
        latestFailure?.let { throw it }
        latestRequests += category
        val records = allRecords().filter { it.category == category }
        if (records.isNotEmpty()) {
            return records
                .filter { it.id !in deletedIds && !it.isAirShot }
                .maxWithOrNull(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
                ?.insulinId
        }
        return latestByCategory[category]
    }

    override suspend fun isInsulinUsed(insulinId: String): Boolean {
        usageFailure?.let { throw it }
        return insulinId in usedInsulinIds
    }
}

internal class FixedInsulinCatalogRepository(
    private val entries: List<InsulinCatalogEntry>,
    private val failure: Throwable? = null,
) : InsulinCatalogRepository {
    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> =
        failure?.let { failure -> flow { throw failure } } ?: flowOf(entries)

    override suspend fun insertCustom(entry: InsulinCatalogEntry) = readOnly()

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = readOnly()

    override suspend fun setHidden(id: String, hidden: Boolean) = readOnly()

    private fun readOnly(): Nothing = error("FixedInsulinCatalogRepository is read-only")
}

internal class FakeSettingsRepository(
    initial: DisplayUnit = DisplayUnit.MG_DL,
    initialSite: InjectionSite? = null,
    initialAirShotWindow: Int = 2,
) : SettingsRepository {
    val saved = mutableListOf<DisplayUnit>()
    val savedSites = mutableListOf<InjectionSite?>()
    var failure: Throwable? = null
    var siteFailure: Throwable? = null
    private val displayUnit = MutableStateFlow(initial)
    private val defaultSite = MutableStateFlow(initialSite)

    override fun observeDisplayUnit(): Flow<DisplayUnit> = displayUnit.asStateFlow()

    override suspend fun setDisplayUnit(unit: DisplayUnit) {
        failure?.let { throw it }
        saved += unit
        displayUnit.value = unit
    }

    override fun observeDefaultInjectionSite(): Flow<InjectionSite?> = defaultSite.asStateFlow()

    override suspend fun setDefaultInjectionSite(site: InjectionSite?) {
        (siteFailure ?: failure)?.let { throw it }
        savedSites += site
        defaultSite.value = site
    }

    private val aiSettings = MutableStateFlow(AiSettings())

    override fun observeAiSettings(): Flow<AiSettings> = aiSettings

    override suspend fun setAiProvider(provider: String?, baseUrl: String?, model: String?) {
        aiSettings.value = aiSettings.value.copy(provider = provider, baseUrl = baseUrl, model = model)
    }

    override suspend fun setAiConsent(host: String, atMs: Long) {
        aiSettings.value = aiSettings.value.copy(consentHost = host, consentAtMs = atMs)
    }

    override suspend fun clearAiConsent() {
        aiSettings.value = aiSettings.value.copy(consentHost = null, consentAtMs = null)
    }

    val savedAirShotWindows = mutableListOf<Int>()
    private val airShotWindow = MutableStateFlow(initialAirShotWindow)

    override fun observeAirShotWindowMinutes(): Flow<Int> = airShotWindow.asStateFlow()

    override suspend fun setAirShotWindowMinutes(minutes: Int) {
        failure?.let { throw it }
        savedAirShotWindows += minutes
        airShotWindow.value = minutes
    }
}

internal class FakeClock(var epochMs: Long, var offsetSeconds: Int = 0) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = offsetSeconds
}

/** One offset change at [transitionEpochMs], enough to model a DST switch. */
internal class FakeLocalOffsetResolver(
    private val transitionEpochMs: Long = Long.MAX_VALUE,
    private val offsetBefore: Int = 0,
    private val offsetFrom: Int = 0,
) : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int =
        if (utcEpochMs < transitionEpochMs) offsetBefore else offsetFrom
}

internal class FakeBasalScheduleRepository : BasalScheduleRepository {
    val saved = mutableListOf<BasalSchedule?>()
    var failure: Throwable? = null
    private val schedule = MutableStateFlow<BasalSchedule?>(null)

    override fun observeSchedule(): Flow<BasalSchedule?> = schedule.asStateFlow()

    override suspend fun save(schedule: BasalSchedule?) {
        failure?.let { throw it }
        saved += schedule
        this.schedule.value = schedule
    }

    fun emit(schedule: BasalSchedule?) {
        this.schedule.value = schedule
    }
}

internal class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}
