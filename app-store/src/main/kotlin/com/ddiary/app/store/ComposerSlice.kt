package com.ddiary.app.store

import com.ddiary.data.SqlDelightFavouriteRepository
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.ActivityEntryService
import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.RestoreRecordUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.UndoSaveUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerActivityPorts
import com.ddiary.ui.screen.composer.ComposerDependencies
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.time.LocalDateTimeConverter
import kotlinx.coroutines.Dispatchers

/**
 * Assembles the composer slice around the process repositories and logging ports, so the Insulin
 * form and the catalog observation share one repository each (docs/architecture.md Section 6;
 * ADR 0007; journal D105).
 */
internal fun composerDependencies(
    repositories: ComposerRepositories,
    mealRepository: MealRepository,
    mealUseCases: MealUseCases,
    logging: LoggingComponents,
    localDateTimeConverter: LocalDateTimeConverter,
): ComposerDependencies {
    val glucoseRepository = repositories.glucose
    val insulinRepository = repositories.insulin
    val insulinCatalogRepository = repositories.insulinCatalog
    val deleteRecord = DeleteRecordUseCase(
        glucoseRepository = glucoseRepository,
        insulinRepository = insulinRepository,
        mealRepository = mealRepository,
        clock = logging.clock,
        logger = logging.logger,
    )
    val resolveDefaultInsulin = ResolveDefaultInsulinUseCase(insulinCatalogRepository, insulinRepository)
    return ComposerDependencies(
        glucoseEntryService = GlucoseEntryService(
            repository = glucoseRepository,
            clock = logging.clock,
            idGenerator = logging.idGenerator,
            logger = logging.logger,
        ),
        insulinEntryService = InsulinEntryService(
            repository = insulinRepository,
            catalogRepository = insulinCatalogRepository,
            resolveDefaultInsulin = resolveDefaultInsulin,
            clock = logging.clock,
            idGenerator = logging.idGenerator,
            logger = logging.logger,
        ),
        mealEntryService = mealEntryService(mealRepository, logging),
        activity = activityPorts(repositories.activity, logging),
        favourites = mealUseCases.favourites, suggestMeals = mealUseCases.suggestMeals,
        repeatMeal = mealUseCases.repeatMeal, quickMeals = mealUseCases.quickMeals,
        observeInsulinCatalog = ObserveInsulinCatalogUseCase(insulinCatalogRepository),
        observeInjectionSites = ObserveInjectionSitesUseCase(repositories.injectionSites),
        resolveDefaultInsulin = resolveDefaultInsulin,
        glucoseRepository = glucoseRepository,
        insulinRepository = insulinRepository,
        mealRepository = mealRepository,
        deleteRecord = deleteRecord,
        restoreRecord = RestoreRecordUseCase(
            glucoseRepository = glucoseRepository,
            insulinRepository = insulinRepository,
            mealRepository = mealRepository,
            clock = logging.clock,
            logger = logging.logger,
        ),
        undoSave = UndoSaveUseCase(
            deleteRecord = deleteRecord,
            glucoseRepository = glucoseRepository,
            insulinRepository = insulinRepository,
            mealRepository = mealRepository,
            clock = logging.clock,
            logger = logging.logger,
        ),
        idGenerator = logging.idGenerator,
        logger = logging.logger,
        clock = logging.clock,
        localDateTimeConverter = localDateTimeConverter,
    )
}

/** Builds the composer slice with the favourites use case over the process database. */
internal fun composerDependencies(
    database: LevelADatabase,
    repositories: ComposerRepositories,
    mealRepository: MealRepository,
    logging: LoggingComponents,
    localDateTimeConverter: LocalDateTimeConverter,
): ComposerDependencies = composerDependencies(
    repositories = repositories,
    mealRepository = mealRepository,
    mealUseCases = mealUseCases(database, mealRepository, logging),
    logging = logging,
    localDateTimeConverter = localDateTimeConverter,
)

private fun mealUseCases(
    database: LevelADatabase,
    mealRepository: MealRepository,
    logging: LoggingComponents,
): MealUseCases {
    val favouriteRepository = SqlDelightFavouriteRepository(database, Dispatchers.IO)
    return MealUseCases(
        favourites = favouritesUseCase(favouriteRepository, mealRepository, logging),
        suggestMeals = suggestMealsUseCase(mealRepository, database),
        repeatMeal = RepeatMealUseCase(logging.clock),
        quickMeals = SuggestQuickMealsUseCase(favouriteRepository, mealRepository, logging.clock),
    )
}

private fun activityPorts(repository: ActivityRepository, logging: LoggingComponents) = ComposerActivityPorts(
    entryService = ActivityEntryService(
        repository = repository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    repository = repository,
)
