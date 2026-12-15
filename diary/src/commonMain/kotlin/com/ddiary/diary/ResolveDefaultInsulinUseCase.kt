package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.first

/**
 * Default insulin of a form opened on a type: the insulin of that type used most recently, or
 * without one the first built-in insulin of that type in catalog order
 * (docs/specs/ui/0002-manual-insulin-logging.md).
 */
class ResolveDefaultInsulinUseCase(
    private val catalogRepository: InsulinCatalogRepository,
    private val repository: InsulinRepository,
) {
    suspend operator fun invoke(category: InsulinCategory): String? {
        val ofCategory = catalogRepository.observeEntries().first()
            .filter { it.category == category && !it.isHidden }
        val recent = repository.latestInsulinIdOf(category)
        return ofCategory.firstOrNull { it.id == recent }?.id
            ?: ofCategory.firstOrNull { it.isBuiltIn }?.id
            ?: ofCategory.firstOrNull()?.id
    }
}
