package com.ddiary.ui.screen.history

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.ui.photo.MealPhotoThumbnailSource

/**
 * Collaborators of the History screen, grouped so every port is still built by the composition
 * root (docs/specs/0006-ui-core.md, ADR 0007).
 */
data class HistoryDependencies(
    val observeHistory: ObserveHistoryUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val observeInjectionSites: ObserveInjectionSitesUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val mealPhotoThumbnails: MealPhotoThumbnailSource? = null,
)
