package com.ddiary.ui.screen.settings

import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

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

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = entries

    override suspend fun insertCustom(entry: InsulinCatalogEntry) = unsupported()

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = unsupported()

    override suspend fun setHidden(id: String, hidden: Boolean) = unsupported()

    private fun unsupported(): Nothing = error("Custom insulin writes are not exercised by the catalog list tests")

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
