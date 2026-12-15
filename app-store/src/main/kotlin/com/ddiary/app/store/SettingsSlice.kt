package com.ddiary.app.store

import com.ddiary.common.IdGenerator
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import com.ddiary.diary.SetDefaultInjectionSiteUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.settings.SettingsDependencies

/** Shares the settings and injection site repositories and logging ports across the settings use cases (ADR 0007). */
data class SettingsSlice(
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val updateDisplayUnit: UpdateDisplayUnitUseCase,
    val observeInjectionSites: ObserveInjectionSitesUseCase,
    val addCustomSite: AddCustomSiteUseCase,
    val renameCustomSite: RenameCustomSiteUseCase,
    val hideCustomSite: HideCustomSiteUseCase,
    val observeDefaultInjectionSite: ObserveDefaultInjectionSiteUseCase,
    val setDefaultInjectionSite: SetDefaultInjectionSiteUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val addCustomInsulin: AddCustomInsulinUseCase,
    val editCustomInsulin: EditCustomInsulinUseCase,
    val hideCustomInsulin: HideCustomInsulinUseCase,
)

internal fun settingsSlice(
    repository: SettingsRepository,
    siteRepository: InjectionSiteRepository,
    catalogRepository: InsulinCatalogRepository,
    insulinRepository: InsulinRepository,
    logging: LoggingComponents,
): SettingsSlice = SettingsSlice(
    observeDisplayUnit = ObserveDisplayUnitUseCase(repository),
    updateDisplayUnit = UpdateDisplayUnitUseCase(
        repository = repository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    observeInjectionSites = ObserveInjectionSitesUseCase(siteRepository),
    addCustomSite = AddCustomSiteUseCase(
        repository = siteRepository,
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
    ),
    renameCustomSite = RenameCustomSiteUseCase(
        repository = siteRepository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    hideCustomSite = HideCustomSiteUseCase(
        repository = siteRepository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    observeDefaultInjectionSite = ObserveDefaultInjectionSiteUseCase(repository),
    setDefaultInjectionSite = SetDefaultInjectionSiteUseCase(
        siteRepository = siteRepository,
        settingsRepository = repository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    observeInsulinCatalog = ObserveInsulinCatalogUseCase(catalogRepository),
    addCustomInsulin = AddCustomInsulinUseCase(
        catalogRepository = catalogRepository,
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
    ),
    editCustomInsulin = EditCustomInsulinUseCase(
        catalogRepository = catalogRepository,
        insulinRepository = insulinRepository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    hideCustomInsulin = HideCustomInsulinUseCase(
        catalogRepository = catalogRepository,
        clock = logging.clock,
        logger = logging.logger,
    ),
)

internal fun SettingsSlice.settingsDependencies(idGenerator: IdGenerator): SettingsDependencies =
    SettingsDependencies(
        observeDisplayUnit = observeDisplayUnit,
        updateDisplayUnit = updateDisplayUnit,
        observeInsulinCatalog = observeInsulinCatalog,
        idGenerator = idGenerator,
        addCustomInsulin = addCustomInsulin,
        editCustomInsulin = editCustomInsulin,
        hideCustomInsulin = hideCustomInsulin,
        observeInjectionSites = observeInjectionSites,
        observeDefaultInjectionSite = observeDefaultInjectionSite,
        setDefaultInjectionSite = setDefaultInjectionSite,
    )
