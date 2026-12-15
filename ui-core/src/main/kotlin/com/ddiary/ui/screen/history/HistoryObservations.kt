package com.ddiary.ui.screen.history

import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase

/** Label lookups History observes for insulin and custom-site names (UI spec 0005). */
data class HistoryObservations(
    val insulinCatalog: ObserveInsulinCatalogUseCase,
    val injectionSites: ObserveInjectionSitesUseCase,
)
