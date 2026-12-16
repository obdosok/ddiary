package com.ddiary.diary

import com.ddiary.common.IdGenerator
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent

/**
 * Turns source insulin events into revisioned import writes for [InsulinEntryService.importBatch]:
 * resolves the catalog insulin from the companion's product name and skips invalid or future
 * active events without failing the batch (docs/specs/0004-diary.md; docs/specs/0003-core-data.md).
 */
internal class InsulinImportBuilder(
    private val idGenerator: IdGenerator,
) {
    suspend fun build(
        events: List<InsulinSourceEvent>,
        now: Long,
        catalogEntries: suspend () -> List<InsulinCatalogEntry>,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): BuiltImport {
        val needsCatalog = events.any { event -> event is InsulinSourceEvent.Active && isEligible(event, now) }
        val entries = if (needsCatalog) catalogEntries() else emptyList()
        val writes = mutableListOf<InsulinImportWrite>()
        var skipped = 0
        var unmatchedProduct = 0
        for (event in events) {
            val outcome = outcome(event, entries, now, resolveDefaultInsulin)
            outcome.write?.let { writes += it }
            if (outcome.write == null) skipped++
            unmatchedProduct += outcome.unmatchedProduct
        }
        return BuiltImport(writes = writes, skipped = skipped, unmatchedProduct = unmatchedProduct)
    }

    // A manual dose must be positive, and source clocks may run slightly ahead but more than 60 s
    // is a bad event; either is skipped without failing the batch (docs/specs/0004-diary.md).
    private fun isEligible(event: InsulinSourceEvent.Active, now: Long): Boolean =
        event.units.units > 0.0 && event.eventTime.utcEpochMs <= now + MAX_FUTURE_SKEW_MS

    private suspend fun outcome(
        event: InsulinSourceEvent,
        entries: List<InsulinCatalogEntry>,
        now: Long,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): EventOutcome = when (event) {
        is InsulinSourceEvent.Active -> {
            if (!isEligible(event, now)) {
                EventOutcome.Skipped
            } else {
                activeOutcome(event, entries, now, resolveDefaultInsulin)
            }
        }
        is InsulinSourceEvent.Deleted -> EventOutcome(
            write = InsulinImportWrite.Deleted(
                source = event.source,
                externalId = event.externalId,
                sourceRevision = event.sourceRevision,
                updatedAtMs = now,
                deletedAtMs = now,
            ),
            unmatchedProduct = 0,
        )
    }

    private suspend fun activeOutcome(
        event: InsulinSourceEvent.Active,
        entries: List<InsulinCatalogEntry>,
        now: Long,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): EventOutcome {
        val resolved = resolve(event, entries, resolveDefaultInsulin) ?: return EventOutcome.Skipped
        return EventOutcome(
            write = InsulinImportWrite.Active(buildImportedRecord(event, resolved, now)),
            unmatchedProduct = if (resolved.matchedProduct) 0 else 1,
        )
    }

    private suspend fun resolve(
        event: InsulinSourceEvent.Active,
        entries: List<InsulinCatalogEntry>,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val product = event.product.trim()
        return when (event.kind) {
            InsulinKind.BOLUS -> resolveForCategory(InsulinCategory.BOLUS, product, entries, resolveDefaultInsulin)
            InsulinKind.BASAL -> resolveForCategory(InsulinCategory.BASAL, product, entries, resolveDefaultInsulin)
            InsulinKind.PRIME -> {
                val matched = findVisibleProduct(entries, product, category = null)
                if (matched != null) {
                    ResolvedInsulin(matched.id, matched.category, matchedProduct = true)
                } else {
                    resolveDefault(InsulinCategory.BOLUS, resolveDefaultInsulin)
                }
            }
        }
    }

    private suspend fun resolveForCategory(
        category: InsulinCategory,
        product: String,
        entries: List<InsulinCatalogEntry>,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val matched = findVisibleProduct(entries, product, category)
        return if (matched != null) {
            ResolvedInsulin(matched.id, category, matchedProduct = true)
        } else {
            resolveDefault(category, resolveDefaultInsulin)
        }
    }

    private fun findVisibleProduct(
        entries: List<InsulinCatalogEntry>,
        product: String,
        category: InsulinCategory?,
    ): InsulinCatalogEntry? = entries.firstOrNull { entry ->
        !entry.isHidden &&
            (category == null || entry.category == category) &&
            entry.name.trim().equals(product, ignoreCase = true)
    }

    private suspend fun resolveDefault(
        category: InsulinCategory,
        resolveDefaultInsulin: suspend (InsulinCategory) -> String?,
    ): ResolvedInsulin? {
        val id = resolveDefaultInsulin(category) ?: return null
        return ResolvedInsulin(id, category, matchedProduct = false)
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
        val unmatchedProduct: Int,
    )

    private data class ResolvedInsulin(
        val insulinId: String,
        val category: InsulinCategory,
        val matchedProduct: Boolean,
    )

    private data class EventOutcome(
        val write: InsulinImportWrite?,
        val unmatchedProduct: Int,
    ) {
        companion object {
            val Skipped = EventOutcome(write = null, unmatchedProduct = 0)
        }
    }

    private companion object {
        const val MAX_FUTURE_SKEW_MS = 60_000L
    }
}
