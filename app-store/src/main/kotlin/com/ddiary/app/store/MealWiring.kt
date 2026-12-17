package com.ddiary.app.store

import com.ddiary.diary.FavouriteRepository
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.MealRepository
import com.ddiary.platform.logging.LoggingComponents

/** Builds the meal entry service of the composer slice (docs/specs/0004-diary.md). */
internal fun mealEntryService(
    mealRepository: MealRepository,
    logging: LoggingComponents,
): MealEntryService = MealEntryService(
    repository = mealRepository,
    clock = logging.clock,
    idGenerator = logging.idGenerator,
    logger = logging.logger,
)

/** Builds the favourites use case of the composer slice (docs/specs/0004-diary.md). */
internal fun favouritesUseCase(
    favouriteRepository: FavouriteRepository,
    mealRepository: MealRepository,
    logging: LoggingComponents,
): FavouritesUseCase = FavouritesUseCase(
    favourites = favouriteRepository,
    meals = mealRepository,
    clock = logging.clock,
    idGenerator = logging.idGenerator,
    logger = logging.logger,
)
