package com.ddiary.diary

import com.ddiary.common.IdGenerator
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import kotlinx.coroutines.flow.first

/**
 * Turns source insulin events into revisioned import writes for [InsulinEntryService.importBatch]:
 * resolves the catalog insulin from the companion's product name and skips invalid or future
 * active events without failing the batch (docs/specs/0004-diary.md; docs/specs/0003-core-data.md).
 */
internal class InsulinImportBuilder(
    private val catalogRepository: InsulinCatalogRepository,
    private val idGenerator: IdGenerator,
) {
    suspend fun build(
        events: List<InsulinSourceEvent>,
        now: Long,
        latestInsulinId: suspend (InsulinCategory) -> String?,
    ): BuiltImport {
        val writes = mutableListOf<InsulinImportWrite>()
        var skipped = 0
        var entries: List<InsulinCatalogEntry>? = null
        for (event in events) {
            val write = when (event) {
                is InsulinSourceEvent.Active -> {
                    val catalog = entries ?: catalogRepository.observeEntries().first().also { entries = it }
                    activeWrite(event, catalog, now, latestInsulinId)
                }
                is InsulinSourceEvent.Deleted -> InsulinImportWrite.Deleted(
                    source = event.source,
                    externalId = event.externalId,
                    sourceRevision = event.sourceRevision,
                    updatedAtMs = now,
                    deletedAtMs = now,
                )
            }
            if (write == null) skipped++ else writes += write
        }
        return BuiltImport(writes = writes, skipped = skipped)
    }

    private suspend fun activeWrite(
        event: InsulinSourceEvent.Active,
        entries: List<InsulinCatalogEntry>,
        now: Long,
        latestInsulinId: suspend (InsulinCategory) -> String?,
    ): InsulinImportWrite? {
        // A manual dose must be positive, and source clocks may run slightly ahead but more than
        // 60 s is a bad event; either is skipped without failing the batch (docs/specs/0004-diary.md).
        val valid = event.units.units > 0.0 && event.eventTime.utcEpochMs <= now + MAX_FUTURE_SKEW_MS
        return if (!valid) {
            null
        } else {
            resolve(event, entries, latestInsulinId)?.let { resolved ->
                InsulinImportWrite.Active(buildImportedRecord(event, resolved, now))
            }
        }
    }

    private suspend fun resolve(
        event: InsulinSourceEvent.Active,
        entries: List<InsulinCatalogEntry>,
        latestInsulinId: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val product = event.product.trim().lowercase()
        return when (event.kind) {
            InsulinKind.BOLUS -> resolveForCategory(InsulinCategory.BOLUS, product, entries, latestInsulinId)
            InsulinKind.BASAL -> resolveForCategory(InsulinCategory.BASAL, product, entries, latestInsulinId)
            InsulinKind.PRIME -> {
                val matched = entries.firstOrNull { entry ->
                    !entry.isHidden && entry.name.trim().lowercase() == product
                }
                if (matched != null) {
                    ResolvedInsulin(matched.id, matched.category)
                } else {
                    resolveByLatestOrBuiltIn(InsulinCategory.BOLUS, entries, latestInsulinId)
                }
            }
        }
    }

    private suspend fun resolveForCategory(
        category: InsulinCategory,
        product: String,
        entries: List<InsulinCatalogEntry>,
        latestInsulinId: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val matched = entries.firstOrNull { entry ->
            !entry.isHidden &&
                entry.category == category &&
                entry.name.trim().lowercase() == product
        }
        return if (matched != null) {
            ResolvedInsulin(matched.id, category)
        } else {
            resolveByLatestOrBuiltIn(category, entries, latestInsulinId)
        }
    }

    private suspend fun resolveByLatestOrBuiltIn(
        category: InsulinCategory,
        entries: List<InsulinCatalogEntry>,
        latestInsulinId: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val latest = latestInsulinId(category)
        if (latest != null) return ResolvedInsulin(latest, category)
        val builtIn = entries.firstOrNull { it.isBuiltIn && it.category == category }
        return builtIn?.let { ResolvedInsulin(it.id, category) }
    }

    private fun buildImportedRecord(
        event: InsulinSourceEvent.Active,
        resolved: ResolvedInsulin,
        now: Long,
    ): InsulinRecord = InsulinRecord(
        id = idGenerator.nextId(),
        insulinId = resolved.insulinId,
        category = resolved.category,
        dose = event.units,
        eventTime = event.eventTime,
        injectionSite = null,
        injectionSide = null,
        isAirShot = event.kind == InsulinKind.PRIME,
        source = event.source,
        externalId = event.externalId,
        updatedAtMs = now,
        sourceRevision = event.sourceRevision,
    )

    internal data class BuiltImport(
        val writes: List<InsulinImportWrite>,
        val skipped: Int,
    )

    private data class ResolvedInsulin(val insulinId: String, val category: InsulinCategory)

    private companion object {
        const val MAX_FUTURE_SKEW_MS = 60_000L
    }
}
