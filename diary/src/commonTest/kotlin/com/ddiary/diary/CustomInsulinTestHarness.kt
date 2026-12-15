package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class FakeCustomInsulinCatalogRepository(
    initial: List<InsulinCatalogEntry>,
) : InsulinCatalogRepository {
    val entries = MutableStateFlow(initial)
    val inserted = mutableListOf<InsulinCatalogEntry>()
    val updated = mutableListOf<Pair<InsulinCatalogEntry, Boolean>>()
    val hiddenChanges = mutableListOf<Pair<String, Boolean>>()
    var readFailure: Throwable? = null
    var writeFailure: Throwable? = null

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = flow {
        readFailure?.let { throw it }
        emitAll(entries)
    }

    override suspend fun insertCustom(entry: InsulinCatalogEntry) {
        writeFailure?.let { throw it }
        inserted += entry
        entries.value = entries.value + entry
    }

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) {
        writeFailure?.let { throw it }
        updated += entry to changeCategory
        entries.value = entries.value.map { existing ->
            if (existing.id != entry.id) {
                existing
            } else if (changeCategory) {
                entry
            } else {
                entry.copy(category = existing.category)
            }
        }
    }

    override suspend fun setHidden(id: String, hidden: Boolean) {
        writeFailure?.let { throw it }
        hiddenChanges += id to hidden
        entries.value = entries.value.map { existing ->
            if (existing.id == id) existing.copy(isHidden = hidden) else existing
        }
    }
}

internal class CustomInsulinTestHarness(
    entries: List<InsulinCatalogEntry> = listOf(
        builtIn("fiasp", "Fiasp", InsulinCategory.BOLUS),
        builtIn("lantus", "Lantus", InsulinCategory.BASAL),
        custom("custom-bolus", "Home Bolus", InsulinCategory.BOLUS),
        custom("custom-basal", "Home Basal", InsulinCategory.BASAL, isHidden = true),
    ),
) {
    val clock = FakeClock(epochMs = 1_700_000_000_000L)
    val logger = FakeLogger()
    val idGenerator = SequentialIdGenerator()
    val catalog = FakeCustomInsulinCatalogRepository(entries)
    val insulin = FakeInsulinRepository()
    val traceId = TraceId("trace-1")
    val add = AddCustomInsulinUseCase(catalog, idGenerator, clock, logger)
    val edit = EditCustomInsulinUseCase(catalog, insulin, clock, logger)
    val hide = HideCustomInsulinUseCase(catalog, clock, logger)

    companion object {
        fun builtIn(
            id: String,
            name: String,
            category: InsulinCategory,
            isHidden: Boolean = false,
        ) = InsulinCatalogEntry(
            id = id,
            name = name,
            category = category,
            onset = null,
            peak = null,
            totalDuration = null,
            isBuiltIn = true,
            isHidden = isHidden,
        )

        fun custom(
            id: String,
            name: String,
            category: InsulinCategory,
            isHidden: Boolean = false,
        ) = InsulinCatalogEntry(
            id = id,
            name = name,
            category = category,
            onset = null,
            peak = null,
            totalDuration = null,
            isBuiltIn = false,
            isHidden = isHidden,
        )
    }
}
