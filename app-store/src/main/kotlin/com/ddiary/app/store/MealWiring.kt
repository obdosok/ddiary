package com.ddiary.app.store

import com.ddiary.data.SqlDelightFoodDefaultsSource
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.FavouriteRepository
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveRecentMealsUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.platform.logging.LoggingComponents
import kotlinx.coroutines.Dispatchers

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

/** Builds the meal suggestions use case over the process database and the bundled food library. */
internal fun suggestMealsUseCase(
    mealRepository: MealRepository,
    database: LevelADatabase,
): SuggestMealsUseCase = SuggestMealsUseCase(
    meals = mealRepository,
    foodDefaults = SqlDelightFoodDefaultsSource(database),
    ioDispatcher = Dispatchers.IO,
    appLanguage = { java.util.Locale.getDefault().language },
)

/** The meal use cases the composer slice needs besides the repository (docs/specs/0006-ui-core.md). */
internal class MealUseCases(
    val favourites: FavouritesUseCase,
    val suggestMeals: SuggestMealsUseCase,
    val repeatMeal: RepeatMealUseCase,
    val recentMeals: ObserveRecentMealsUseCase,
    val quickMeals: SuggestQuickMealsUseCase,
)
