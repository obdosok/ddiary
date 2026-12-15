package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/**
 * Read entry point for the NFC default injection site (`null` means Not set); the repository port
 * owns persistence and observed updates (docs/specs/0004-diary.md; UI spec 0005).
 */
class ObserveDefaultInjectionSiteUseCase(private val repository: SettingsRepository) {
    operator fun invoke(): Flow<InjectionSite?> = repository.observeDefaultInjectionSite()
}
