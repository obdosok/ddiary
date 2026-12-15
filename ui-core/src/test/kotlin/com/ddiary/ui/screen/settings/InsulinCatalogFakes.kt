package com.ddiary.ui.screen.settings

import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal fun catalogEntry(
    id: String,
    name: String,
    category: InsulinCategory,
    isBuiltIn: Boolean = true,
): InsulinCatalogEntry = InsulinCatalogEntry(
    id = id,
    name = name,
    category = category,
    onset = null,
    peak = null,
    totalDuration = null,
    isBuiltIn = isBuiltIn,
)

internal class CatalogFakeRepository(
    initial: List<InsulinCatalogEntry> = defaultCatalog(),
) : InsulinCatalogRepository {
    val entries = MutableStateFlow(initial)
    val inserted = mutableListOf<InsulinCatalogEntry>()
    val updated = mutableListOf<Pair<InsulinCatalogEntry, Boolean>>()
    val hiddenChanges = mutableListOf<Pair<String, Boolean>>()
    var writeFailure: Throwable? = null
    private var observationGate: CompletableDeferred<Unit>? = null

    fun delayObservations() {
        observationGate = CompletableDeferred()
    }

    fun releaseObservations() {
        observationGate?.complete(Unit)
    }

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> {
        val gate = observationGate ?: return entries
        return flow {
            gate.await()
            emitAll(entries)
        }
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

    fun emit(entries: List<InsulinCatalogEntry>) {
        this.entries.value = entries
    }

    companion object {
        fun defaultCatalog(): List<InsulinCatalogEntry> = listOf(
            catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS).copy(
                onset = "~5 min",
                peak = "30–90 min",
                totalDuration = "3–5 h",
            ),
            catalogEntry("lantus", "Lantus", InsulinCategory.BASAL),
            catalogEntry("tresiba", "Tresiba", InsulinCategory.BASAL),
        )
    }
}
