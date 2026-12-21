package com.ddiary.ui.screen.history

import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal class HistoryFakeGlucoseRepository : GlucoseRepository {
    var failure: Throwable? = null
    var searchFailure: Throwable? = null
    private val readings = MutableStateFlow<List<GlucoseReading>>(emptyList())

    fun emit(records: List<GlucoseReading>) {
        readings.value = records
    }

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
    ): List<GlucoseSample> = readings.value.automaticSamplesBetween(fromUtcEpochMs, toUtcEpochMs)

    override fun observeReadings(): Flow<List<GlucoseReading>> = failedOr { readings.asStateFlow() }

    override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings.asStateFlow()

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = failedOr {
        readings.map { list ->
            list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }
    }

    override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> = failedOr {
        readings.map { list ->
            list.filter {
                it.source == SourceId.MANUAL &&
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs
            }
        }
    }

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> = failedOr {
        readings.map { list ->
            list.filter {
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }
        }
    }

    override fun observeLatestReading(): Flow<GlucoseReading?> = failedOr {
        readings.map { list ->
            list.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                .maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> = failedOr {
        readings.map { list ->
            list.filter {
                it.source == SourceId.MANUAL && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
            }
                .sortedWith(
                    compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }
    }

    override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> = failedOr {
        readings.map { list ->
            list.any {
                it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                    (source == null || it.source == source) &&
                    it.eventTime.utcEpochMs < utcEpochMs
            }
        }
    }

    override fun observeSearchReadings(
        source: SourceId,
        filter: HistorySearchFilter,
    ): Flow<List<GlucoseReading>> =
        if (!filter.matchGlucose) {
            flowOf(emptyList())
        } else {
            failedOr(searchFailure) {
                readings.map { list ->
                    list.filter { it.source == source && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                }
            }
        }

    private fun <T> failedOr(error: Throwable? = failure, flowProvider: () -> Flow<T>): Flow<T> =
        error?.let { failure -> flow { throw failure } } ?: flowProvider()
}

internal class HistoryFakeInsulinRepository : InsulinRepository {
    var failure: Throwable? = null
    var searchFailure: Throwable? = null
    private val doses = MutableStateFlow<List<InsulinRecord>>(emptyList())

    fun emitDoses(records: List<InsulinRecord>) {
        doses.value = records
    }

    override suspend fun save(record: InsulinRecord) = Unit

    override suspend fun findActiveById(id: String): InsulinRecord? = null

    override suspend fun update(record: InsulinRecord) = Unit

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false

    override fun observeVisibleDoses(): Flow<List<InsulinRecord>> = failedOr { doses.asStateFlow() }

    override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> = failedOr {
        doses.map { list ->
            list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }
    }

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> = failedOr {
        doses.map { list ->
            list.filter {
                it.eventTime.utcEpochMs >= fromUtcEpochMs && it.eventTime.utcEpochMs < toUtcEpochMs
            }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> = failedOr {
        doses.map { list ->
            list.filter { !it.isAirShot }
                .sortedWith(
                    compareByDescending<InsulinRecord> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }
    }

    override fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?> = failedOr {
        doses.map { list ->
            list.filter { !it.isAirShot && it.category == InsulinCategory.BOLUS }
                .maxWithOrNull(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> = failedOr {
        doses.map { list ->
            list.filter { !it.isAirShot && it.eventTime.utcEpochMs >= fromUtcEpochMs }
                .sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult =
        InsulinImportWriteResult(written = 0, ignored = 0)

    override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> = failedOr {
        doses.map { list -> list.any { it.eventTime.utcEpochMs < utcEpochMs } }
    }

    override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> =
        failedOr(searchFailure) {
            doses.map { list ->
                list.filter { record ->
                    val site = record.injectionSite?.value
                    (record.category == InsulinCategory.BOLUS && filter.matchBolus) ||
                        (record.category == InsulinCategory.BASAL && filter.matchBasal) ||
                        insulinName(record.insulinId).contains(filter.query) ||
                        site != null && (site.contains(filter.query) || site in filter.matchedSites)
                }
            }
        }

    private fun insulinName(id: String): String = when (id) {
        "fiasp" -> "fiasp"
        "lantus" -> "lantus"
        else -> id.lowercase()
    }

    override suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord? = null

    override suspend fun latestInsulinIdOf(category: InsulinCategory): String? = null

    override suspend fun isInsulinUsed(insulinId: String): Boolean = false

    private fun <T> failedOr(error: Throwable? = failure, flowProvider: () -> Flow<T>): Flow<T> =
        error?.let { failure -> flow { throw failure } } ?: flowProvider()
}

internal class HistoryFakeMealRepository : MealRepository {
    var failure: Throwable? = null
    private val meals = MutableStateFlow<List<MealReading>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())

    fun emitMeals(records: List<MealReading>) {
        meals.value = records
        deletedIds.value = emptySet()
    }

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        MealImportWriteResult(written = 0, ignored = 0)

    override suspend fun insertManual(reading: MealReading) {
        failure?.let { throw it }
        meals.value = meals.value + reading
    }

    override suspend fun findActiveById(id: String): MealReading? {
        failure?.let { throw it }
        return meals.value.lastOrNull { it.id == id && it.id !in deletedIds.value }
    }

    override suspend fun update(reading: MealReading): Boolean {
        failure?.let { throw it }
        if (reading.id in deletedIds.value || meals.value.none { it.id == reading.id }) return false
        meals.value = meals.value.map { if (it.id == reading.id) reading else it }
        return true
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        if (id in deletedIds.value || meals.value.none { it.id == id }) return false
        deletedIds.value = deletedIds.value + id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        failure?.let { throw it }
        if (id !in deletedIds.value) return false
        deletedIds.value = deletedIds.value - id
        return true
    }

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        failedOr {
            combine(meals, deletedIds) { list, deleted ->
                list.filter {
                    it.id !in deleted && it.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs
                }.sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }
        }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = failedOr {
        combine(meals, deletedIds) { list, deleted ->
            list.any { it.id !in deleted && it.eventTime.utcEpochMs < utcEpochMs }
        }
    }

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = failedOr {
        combine(meals, deletedIds) { list, deleted ->
            list.filter { it.id !in deleted }
                .sortedWith(
                    compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                ).take(limit.toInt())
        }
    }

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> {
        failure?.let { throw it }
        val normalized = query.lowercase()
        return meals.value
            .filter { it.id !in deletedIds.value }
            .filter {
                (it.meal.components.isNotEmpty() || it.meal.source == SourceId.MANUAL && it.meal.text.isNotBlank()) &&
                    searchKey(it).contains(normalized)
            }
            .sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            )
            .take(limit)
    }

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> {
        failure?.let { throw it }
        val normalized = query.lowercase()
        return meals.value
            .filter { it.id !in deletedIds.value }
            .sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            )
            .flatMap { it.meal.components }
            .filter { component ->
                val key = component.name.trim().lowercase()
                normalized.isEmpty() || key.contains(normalized)
            }
            .distinctBy { it.name.trim().lowercase() }
            .take(limit)
    }

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> = failedOr {
        val normalized = query.lowercase()
        combine(meals, deletedIds) { list, deleted ->
            list.filter { meal ->
                meal.id !in deleted &&
                    (normalized.isEmpty() || searchKey(meal).contains(normalized))
            }.sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    private fun searchKey(reading: MealReading): String =
        (reading.meal.text + " " + reading.meal.components.joinToString(" ") { it.name })
            .trim()
            .lowercase()

    private fun <T> failedOr(flowProvider: () -> Flow<T>): Flow<T> =
        failure?.let { failure -> flow { throw failure } } ?: flowProvider()
}

internal class HistoryFakeCatalogRepository(
    entries: List<InsulinCatalogEntry> = historyCatalog(),
) : InsulinCatalogRepository {
    private val entries = MutableStateFlow(entries)

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = entries

    override suspend fun insertCustom(entry: InsulinCatalogEntry) = unsupported()

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = unsupported()

    override suspend fun setHidden(id: String, hidden: Boolean) = unsupported()

    private fun unsupported(): Nothing = error("Custom insulin writes are not exercised in history UI tests")

    fun emit(newEntries: List<InsulinCatalogEntry>) {
        entries.value = newEntries
    }
}

internal class HistoryFakeSiteRepository(
    initial: List<CustomInjectionSite> = emptyList(),
) : InjectionSiteRepository {
    val sites = MutableStateFlow(initial)

    override fun observeSites(): Flow<List<CustomInjectionSite>> = sites

    override suspend fun insertCustom(site: CustomInjectionSite): Unit = unsupported()

    override suspend fun renameCustom(id: String, name: String): Unit = unsupported()

    override suspend fun setHidden(id: String, hidden: Boolean): Unit = unsupported()

    private fun unsupported(): Nothing = error("Site writes are not exercised in history tests")
}

internal fun historyCatalog(): List<InsulinCatalogEntry> = listOf(
    InsulinCatalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS, null, null, null, true),
    InsulinCatalogEntry("lantus", "Lantus", InsulinCategory.BASAL, null, null, null, true),
)

/** Observable in-memory activity port for the History feed; reads follow the overlap rule of the adapter. */
internal class HistoryFakeActivityRepository : ActivityRepository {
    private val sessions = MutableStateFlow<Map<String, ActivitySession>>(emptyMap())

    fun emit(vararg values: ActivitySession) {
        sessions.value = values.associateBy { it.id }
    }

    override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun findActiveById(id: String): ActivitySession? = sessions.value[id]

    override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) = error("not used")

    override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("not used")

    override suspend fun restoreSession(id: String): Boolean = error("not used")

    override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult =
        error("not used")

    override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> = flowOf(emptyList())

    override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> =
        sessions.map { all -> all.values.filter { it.start.utcEpochMs <= toUtcMs && it.endUtcMs >= fromUtcMs } }
}
