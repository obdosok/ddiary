package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.first

/**
 * Adds a custom insulin to the catalog: trimmed unique name (case-insensitive, 1–40 chars),
 * required category, and free-text timings trimmed with blank as `null` (UI spec 0005; D130).
 */
class AddCustomInsulinUseCase(
    private val catalogRepository: InsulinCatalogRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(
        name: String,
        category: InsulinCategory?,
        timings: CustomInsulinTimings = CustomInsulinTimings(),
        traceId: TraceId,
    ): CustomInsulinResult {
        val normalizedName = name.trim()
        val nameProblem = validateCustomInsulinName(normalizedName)
        return when {
            nameProblem != null -> nameProblem
            category == null -> CustomInsulinResult.CategoryRequired
            else -> addValidated(normalizedName, category, timings, traceId)
        }
    }

    private suspend fun addValidated(
        name: String,
        category: InsulinCategory,
        timings: CustomInsulinTimings,
        traceId: TraceId,
    ): CustomInsulinResult {
        val entries = persistInsulinCatalog(traceId, clock, logger) {
            catalogRepository.observeEntries().first()
        }
        if (entries.hasNameTaken(name)) return CustomInsulinResult.NameTaken
        val entry = InsulinCatalogEntry(
            id = idGenerator.nextId(),
            name = name,
            category = category,
            onset = normalizedTiming(timings.onset),
            peak = normalizedTiming(timings.peak),
            totalDuration = normalizedTiming(timings.duration),
            isBuiltIn = false,
            isHidden = false,
        )
        persistInsulinCatalog(traceId, clock, logger) { catalogRepository.insertCustom(entry) }
        return CustomInsulinResult.Saved(entry)
    }
}
