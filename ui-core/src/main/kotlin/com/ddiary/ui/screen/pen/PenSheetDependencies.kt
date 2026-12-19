package com.ddiary.ui.screen.pen

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.PenRegistry
import com.ddiary.diary.PenScanImporter
import com.ddiary.diary.RememberPenUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.ToggleAirShotUseCase
import com.ddiary.diary.UndoPenImportUseCase
import com.ddiary.ui.format.InsulinDoseFormatter

/** The services the pen sheet's state holder calls; the composition root builds them from `:diary`. */
data class PenSheetDependencies(
    val importer: PenScanImporter,
    val rememberPen: RememberPenUseCase,
    val undoImport: UndoPenImportUseCase,
    val toggleAirShot: ToggleAirShotUseCase,
    val penRegistry: PenRegistry,
    val observeCatalog: ObserveInsulinCatalogUseCase,
    val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    val observeDefaultSite: ObserveDefaultInjectionSiteUseCase,
    val observeSites: ObserveInjectionSitesUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val formatter: InsulinDoseFormatter,
)
