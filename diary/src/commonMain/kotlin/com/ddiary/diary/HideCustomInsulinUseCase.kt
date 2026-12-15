package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/**
 * Hides a custom insulin from pickers while keeping its catalog row for existing records; custom
 * insulins are never deleted, and built-in rows cannot be hidden (UI spec 0005; D130).
 */
class HideCustomInsulinUseCase(
    private val catalogRepository: InsulinCatalogRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(id: String, traceId: TraceId): CustomInsulinResult {
        val entries = persistInsulinCatalog(traceId, clock, logger) {
            catalogRepository.observeEntries().first()
        }
        val existing = entries.firstOrNull { it.id == id }
        return when {
            existing == null || existing.isBuiltIn -> CustomInsulinResult.NotCustom
            else -> {
                val hidden = existing.copy(isHidden = true)
                persistInsulinCatalog(traceId, clock, logger) { catalogRepository.setHidden(id, true) }
                CustomInsulinResult.Hidden(hidden)
            }
        }
    }
}
