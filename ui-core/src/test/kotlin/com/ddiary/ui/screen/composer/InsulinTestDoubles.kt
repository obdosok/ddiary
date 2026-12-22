package com.ddiary.ui.screen.composer

import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.EmptyFoodDefaultsSource
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.ui.screen.manualglucose.FakeClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

internal const val FIASP = "fiasp"
internal const val LANTUS = "lantus"
internal const val HUMALOG = "humalog"

internal fun catalogEntry(id: String, category: InsulinCategory): InsulinCatalogEntry =
    InsulinCatalogEntry(
        id = id,
        name = id.replaceFirstChar { it.uppercase() },
        category = category,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
    )

internal fun insulinCatalog(): List<InsulinCatalogEntry> = listOf(
    catalogEntry(FIASP, InsulinCategory.BOLUS),
    catalogEntry(LANTUS, InsulinCategory.BASAL),
    catalogEntry(HUMALOG, InsulinCategory.BOLUS),
)

internal class FakeInsulinRepository : InsulinRepository {
    val saved = mutableListOf<InsulinRecord>()
    val updated = mutableListOf<InsulinRecord>()
    val softDeleted = mutableListOf<String>()
    val restored = mutableListOf<String>()
    var duplicate: InsulinRecord? = null
    var duplicateChecks = 0
    var saveFailure: Throwable? = null
    var saveGate: CompletableDeferred<Unit>? = null
    var latestGate: CompletableDeferred<Unit>? = null
    val latestByCategory = mutableMapOf<InsulinCategory, String>()
    private val visibleDoses = MutableStateFlow<List<InsulinRecord>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun save(record: InsulinRecord) {
        saveGate?.await()
        saveFailure?.let { throw it }
        saved += record
    }

    override suspend fun findActiveById(id: String): InsulinRecord? =
        if (id in deletedIds.value) null else activeRecord(id)

    private fun activeRecord(id: String): InsulinRecord? =
        (visibleDoses.value + saved + updated).lastOrNull { it.id == id }

    override suspend fun update(record: InsulinRecord) {
        saveFailure?.let { throw it }
        updated += record
        visibleDoses.update { list -> list.map { if (it.id == record.id) record else it } }
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        saveFailure?.let { throw it }
        if (id in deletedIds.value || activeRecord(id) == null) return false
        deletedIds.update { it + id }
        softDeleted += id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        saveFailure?.let { throw it }
        if (id !in deletedIds.value) return false
        deletedIds.update { it - id }
        restored += id
        return true
    }

    override fun observeVisibleDoses(): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedIds) { list, deleted -> list.filterNot { it.id in deleted } }

    override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.filter { it.id !in deleted && it.eventTime.utcEpochMs >= fromUtcEpochMs }
        }

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.filter {
                it.id !in deleted &&
                    it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                    it.eventTime.utcEpochMs < toUtcEpochMs
            }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.filter { it.id !in deleted && !it.isAirShot }
                .sortedWith(
                    compareByDescending<InsulinRecord> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }

    override fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.filter { it.id !in deleted && !it.isAirShot && it.category == InsulinCategory.BOLUS }
                .maxWithOrNull(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.filter {
                it.id !in deleted && !it.isAirShot && it.eventTime.utcEpochMs >= fromUtcEpochMs
            }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult =
        InsulinImportWriteResult(written = 0, ignored = 0)

    override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> =
        combine(visibleDoses, deletedIds) { list, deleted ->
            list.any { it.id !in deleted && it.eventTime.utcEpochMs < utcEpochMs }
        }

    override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> = flowOf(emptyList())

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
        return duplicate
    }

    override suspend fun latestInsulinIdOf(category: InsulinCategory): String? {
        latestGate?.await()
        return latestByCategory[category]
    }

    override suspend fun isInsulinUsed(insulinId: String): Boolean = false
}

internal class FakeInsulinCatalogRepository(
    entries: List<InsulinCatalogEntry> = insulinCatalog(),
) : InsulinCatalogRepository {
    private val entriesFlow = MutableStateFlow(entries)

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = entriesFlow

    override suspend fun insertCustom(entry: InsulinCatalogEntry) = unsupported()

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = unsupported()

    override suspend fun setHidden(id: String, hidden: Boolean) = unsupported()

    private fun unsupported(): Nothing = error("Custom insulin writes are not exercised in composer UI tests")

    fun emit(entries: List<InsulinCatalogEntry>) {
        entriesFlow.value = entries
    }
}

internal class FakeSiteRepository(
    initial: List<CustomInjectionSite> = emptyList(),
) : InjectionSiteRepository {
    private val sites = MutableStateFlow(initial)

    override fun observeSites(): Flow<List<CustomInjectionSite>> = sites

    override suspend fun insertCustom(site: CustomInjectionSite): Unit = unsupported()

    override suspend fun renameCustom(id: String, name: String): Unit = unsupported()

    override suspend fun setHidden(id: String, hidden: Boolean): Unit = unsupported()

    fun emit(newSites: List<CustomInjectionSite>) {
        sites.value = newSites
    }

    private fun unsupported(): Nothing = error("Site writes are not exercised in composer tests")
}

internal class InsulinFakes(
    val repository: FakeInsulinRepository = FakeInsulinRepository(),
    val catalog: FakeInsulinCatalogRepository = FakeInsulinCatalogRepository(),
    val sites: FakeSiteRepository = FakeSiteRepository(),
    val meal: FakeMealRepository = FakeMealRepository(),
    val favourites: FakeFavouriteRepository = FakeFavouriteRepository(),
    val foodDefaults: FoodDefaultsSource = EmptyFoodDefaultsSource,
) {
    /** The meal form's AI collaborators, set by the AI tests only. */
    var mealAi: MealAiSupport? = null
    var mealPhotos: com.ddiary.ui.photo.MealPhotoSupport? = null
    var mealBarcode: com.ddiary.ui.barcode.MealBarcodeSupport? = null
    var activity: FakeComposerActivityRepository = FakeComposerActivityRepository()
}

internal fun existingInsulinRecord(
    clock: FakeClock,
    doseUnits: Double = 4.0,
    hour: Int = 13,
    minute: Int = 20,
    source: SourceId = SourceId.MANUAL,
): InsulinRecord = InsulinRecord(
    id = "existing-1",
    insulinId = FIASP,
    category = InsulinCategory.BOLUS,
    dose = InsulinUnits(doseUnits),
    eventTime = EventTime(epochMs(2026, 12, 14, hour, minute), utcOffsetSeconds = 0),
    injectionSite = InjectionSite.ABDOMEN,
    injectionSide = InjectionSide.LEFT,
    isAirShot = false,
    source = source,
    externalId = null,
    updatedAtMs = clock.epochMs,
)

internal fun runInsulinFormTest(block: suspend TestScope.() -> Unit) = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
        block()
    } finally {
        Dispatchers.resetMain()
    }
}
