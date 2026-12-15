package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.first

/**
 * Edits a custom insulin's name and timings; the category changes only while no dose uses the
 * insulin, and built-in rows are never edited (UI spec 0005; D130).
 */
class EditCustomInsulinUseCase(
    private val catalogRepository: InsulinCatalogRepository,
    private val insulinRepository: InsulinRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(
        id: String,
        name: String,
        category: InsulinCategory?,
        timings: CustomInsulinTimings,
        traceId: TraceId,
    ): CustomInsulinResult {
        val normalizedName = name.trim()
        val nameProblem = validateCustomInsulinName(normalizedName)
        return when {
            nameProblem != null -> nameProblem
            category == null -> CustomInsulinResult.CategoryRequired
            else -> editValidated(id, normalizedName, category, timings, traceId)
        }
    }

    private suspend fun editValidated(
        id: String,
        name: String,
        category: InsulinCategory,
        timings: CustomInsulinTimings,
        traceId: TraceId,
    ): CustomInsulinResult {
        val entries = persistInsulinCatalog(traceId, clock, logger) {
            catalogRepository.observeEntries().first()
        }
        val existing = entries.firstOrNull { it.id == id }
        return when {
            existing == null || existing.isBuiltIn -> CustomInsulinResult.NotCustom
            entries.hasNameTaken(name, excludingId = id) -> CustomInsulinResult.NameTaken
            else -> updateValidated(existing, name, category, timings, traceId)
        }
    }

    private suspend fun updateValidated(
        existing: InsulinCatalogEntry,
        name: String,
        category: InsulinCategory,
        timings: CustomInsulinTimings,
        traceId: TraceId,
    ): CustomInsulinResult {
        val categoryChanged = category != existing.category
        val categoryLocked = categoryChanged && persistInsulinCatalog(traceId, clock, logger) {
            insulinRepository.isInsulinUsed(existing.id)
        }
        return if (categoryLocked) {
            CustomInsulinResult.TypeLocked
        } else {
            val updated = existing.copy(
                name = name,
                category = category,
                onset = normalizedTiming(timings.onset),
                peak = normalizedTiming(timings.peak),
                totalDuration = normalizedTiming(timings.duration),
            )
            persistInsulinCatalog(traceId, clock, logger) {
                catalogRepository.updateCustom(updated, changeCategory = categoryChanged)
            }
            CustomInsulinResult.Saved(updated)
        }
    }
}
