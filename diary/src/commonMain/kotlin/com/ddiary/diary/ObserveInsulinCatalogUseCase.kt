package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCatalogEntry
import kotlinx.coroutines.flow.Flow

/**
 * Read entry point for the insulin catalog; catalog order and built-in flags stay the repository
 * port's contract (docs/specs/0004-diary.md).
 */
class ObserveInsulinCatalogUseCase(private val repository: InsulinCatalogRepository) {
    operator fun invoke(): Flow<List<InsulinCatalogEntry>> = repository.observeEntries()
}
