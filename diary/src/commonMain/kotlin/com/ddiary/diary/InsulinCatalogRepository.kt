package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCatalogEntry
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007). Entries come in stable catalog order,
 * as docs/spec.md section 5.2 lists them, with built-in rows flagged so the first built-in of a
 * category is the form default (docs/specs/ui/0002-manual-insulin-logging.md). Observations keep
 * hidden entries so History and the editor still resolve their names. Custom writes never change
 * built-in rows (docs/specs/0003-core-data.md; D130).
 */
interface InsulinCatalogRepository {
    fun observeEntries(): Flow<List<InsulinCatalogEntry>>

    suspend fun insertCustom(entry: InsulinCatalogEntry)

    suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean)

    suspend fun setHidden(id: String, hidden: Boolean)
}
