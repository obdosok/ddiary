package com.ddiary.ui.screen.settings

import com.ddiary.common.IdGenerator
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.diary.SetDefaultInjectionSiteUseCase
import com.ddiary.diary.UpdateDisplayUnitUseCase

/** Collaborators of Settings, built by the composition root (docs/specs/0006-ui-core.md, ADR 0007). */
data class SettingsDependencies(
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val updateDisplayUnit: UpdateDisplayUnitUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val idGenerator: IdGenerator,
    val addCustomInsulin: AddCustomInsulinUseCase,
    val editCustomInsulin: EditCustomInsulinUseCase,
    val hideCustomInsulin: HideCustomInsulinUseCase,
    val observeInjectionSites: ObserveInjectionSitesUseCase,
    val observeDefaultInjectionSite: ObserveDefaultInjectionSiteUseCase,
    val setDefaultInjectionSite: SetDefaultInjectionSiteUseCase,
    val addCustomSite: AddCustomSiteUseCase,
    val renameCustomSite: RenameCustomSiteUseCase,
    val hideCustomSite: HideCustomSiteUseCase,
    val observeBasalSchedule: ObserveBasalScheduleUseCase,
    val saveBasalSchedule: SaveBasalScheduleUseCase,
    val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
)
