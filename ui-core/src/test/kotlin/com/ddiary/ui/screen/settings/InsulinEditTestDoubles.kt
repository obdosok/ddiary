package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal fun customCatalogEntry(
    id: String = "custom-bolus",
    name: String = "Home Bolus",
    category: InsulinCategory = InsulinCategory.BOLUS,
): com.ddiary.domain.insulin.InsulinCatalogEntry = catalogEntry(
    id = id,
    name = name,
    category = category,
    isBuiltIn = false,
)

internal class UsageInsulinRepository : InsulinRepository {
    var used = mutableSetOf<String>()

    override suspend fun save(record: InsulinRecord) = unsupported()

    override suspend fun findActiveById(id: String): InsulinRecord? = null

    override suspend fun update(record: InsulinRecord) = unsupported()

    override fun observeVisibleDoses(): Flow<List<InsulinRecord>> = flowOf(emptyList())

    override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> = flowOf(emptyList())

    override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> = flowOf(emptyList())

    override fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?> = flowOf(null)

    override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        flowOf(emptyList())

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> = flowOf(emptyList())

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult =
        InsulinImportWriteResult(written = 0, ignored = 0)

    override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

    override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> =
        flowOf(emptyList())

    override suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord? = null

    override suspend fun latestInsulinIdOf(category: InsulinCategory): String? = null

    override suspend fun isInsulinUsed(insulinId: String): Boolean = insulinId in used

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = unsupported()

    override suspend fun restore(id: String): Boolean = unsupported()

    private fun unsupported(): Nothing = error("Doses are not exercised by the insulin edit tests")
}

internal class InsulinEditHarness(
    val catalog: CatalogFakeRepository = CatalogFakeRepository(
        listOf(
            catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
            customCatalogEntry().copy(
                onset = "~5 min",
                peak = "30–90 min",
                totalDuration = "3–5 h",
            ),
        ),
    ),
) {
    val clock = FakeClock(1_700_000_000_000L)
    val logger = FakeLogger()
    val idGenerator = FakeIdGenerator()
    val insulin = UsageInsulinRepository()
    val add = AddCustomInsulinUseCase(catalog, idGenerator, clock, logger)
    val edit = EditCustomInsulinUseCase(catalog, insulin, clock, logger)
    val hide = HideCustomInsulinUseCase(catalog, clock, logger)
    val observe = ObserveInsulinCatalogUseCase(catalog)
    var onViewModelCreated: (InsulinEditViewModel) -> Unit = {}

    fun viewModel(handle: SavedStateHandle = SavedStateHandle()): InsulinEditViewModel =
        InsulinEditViewModel(
            addCustomInsulin = add,
            editCustomInsulin = edit,
            hideCustomInsulin = hide,
            observeInsulinCatalog = observe,
            idGenerator = idGenerator,
            savedStateHandle = handle,
        ).also(onViewModelCreated)
}
