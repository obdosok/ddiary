package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/** Read entry point for the optional NFC default injection site (UI spec 0005). */
class ObserveDefaultInjectionSiteUseCase(private val repository: SettingsRepository) {
    operator fun invoke(): Flow<InjectionSite?> = repository.observeDefaultInjectionSite()
}
