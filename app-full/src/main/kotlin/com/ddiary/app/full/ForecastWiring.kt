package com.ddiary.app.full

import com.ddiary.dataf.SqlDelightModelProfileRepository
import com.ddiary.dataf.db.LevelFDatabase
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.forecast.BaselineForecastEngine
import com.ddiary.model.ModelSnapshotService
import com.ddiary.platform.logging.LoggingComponents
import kotlinx.coroutines.Dispatchers

/** The live forecast as a background job; `full` only, `store` has no forecast (T09.13, ADR 0014 Section 5). */
internal fun DdiaryApplication.forecastProvider(
    logging: LoggingComponents,
    glucoseRepository: GlucoseRepository,
    mealRepository: MealRepository,
    insulinRepository: InsulinRangeReadRepository,
    levelFDatabase: LevelFDatabase,
): ForecastProvider {
    val snapshots = ModelSnapshotService(
        insulinRepository,
        mealRepository,
        SqlDelightModelProfileRepository(levelFDatabase, logging.clock, Dispatchers.IO),
        logging.logger,
        logging.idGenerator,
    )
    return ForecastProvider(
        changes = dataChanges.observeChanges(),
        sources = ForecastSources(
            readingsBetween = glucoseRepository::observeReadingsBetween,
            mealsBetween = mealRepository::observeMealsBetween,
            snapshotAt = snapshots::snapshotAt,
        ),
        engine = BaselineForecastEngine(),
        clock = logging.clock,
        failures = AlertFailureLog(logging.logger, logging.clock, logging.idGenerator),
    )
}
