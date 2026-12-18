package com.ddiary.app.store

import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.screen.history.HistoryDependencies

/** Assembles the History slice around the process repositories; the rows show meal cover photos (T04.33). */
internal fun historyDependencies(
    repositories: ComposerRepositories,
    mealRepository: MealRepository,
    logging: LoggingComponents,
    photoThumbnails: MealPhotoThumbnailSource,
): HistoryDependencies = HistoryDependencies(
    observeHistory = ObserveHistoryUseCase(repositories.glucose, repositories.insulin, mealRepository, logging.clock),
    observeInsulinCatalog = ObserveInsulinCatalogUseCase(repositories.insulinCatalog),
    observeInjectionSites = ObserveInjectionSitesUseCase(repositories.injectionSites),
    idGenerator = logging.idGenerator,
    logger = logging.logger,
    clock = logging.clock,
    mealPhotoThumbnails = photoThumbnails,
)
