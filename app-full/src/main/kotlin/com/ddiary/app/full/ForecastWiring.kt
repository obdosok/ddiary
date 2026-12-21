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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** The live forecast as a background job; `full` only, `store` has no forecast (T09.13, ADR 0014 Section 5). */
internal fun DdiaryApplication.forecastProvider(
    logging: LoggingComponents,
    glucoseRepository: GlucoseRepository,
    mealRepository: MealRepository,
    insulinRepository: InsulinRangeReadRepository,
    levelFDatabase: LevelFDatabase,
): ForecastProvider {
    val profile = SqlDelightModelProfileRepository(levelFDatabase, logging.clock, Dispatchers.IO)
    val snapshots = ModelSnapshotService(
        insulinRepository,
        mealRepository,
        profile,
        logging.logger,
        logging.idGenerator,
        ::absorptionTauFor,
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
        modelChanges = merge(profile.observe().map { }, profile.observeManualTimings().map { }),
    )
}
