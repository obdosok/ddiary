package com.ddiary.app.store

import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.platform.logging.LoggingComponents

/** Shares one settings repository and the process logging ports across the settings use cases (ADR 0007). */
data class SettingsSlice(
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val updateDisplayUnit: UpdateDisplayUnitUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
)

internal fun settingsSlice(
    repository: SettingsRepository,
    catalogRepository: InsulinCatalogRepository,
    logging: LoggingComponents,
): SettingsSlice = SettingsSlice(
    observeDisplayUnit = ObserveDisplayUnitUseCase(repository),
    updateDisplayUnit = UpdateDisplayUnitUseCase(
        repository = repository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    observeInsulinCatalog = ObserveInsulinCatalogUseCase(catalogRepository),
)
