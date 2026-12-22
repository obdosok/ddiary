package com.ddiary.app.full

import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.diary.SettingsRepository
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.refreshWidget
import com.ddiary.platform.widget.startWidgetRefreshOnLatestReading
import com.ddiary.ui.full.home.levelBGlanceLabels
import com.ddiary.ui.full.widget.widgetLevelFLabels
import com.ddiary.ui.reading.readingSummaryDisplay
import java.util.Locale
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Wires the home-screen widget to the shared repositories and refreshes it on every new reading, new forecast
 * result and insulin change (T11.39).
 */
internal fun widgetWiring(
    app: DdiaryApplication,
    repositories: WidgetRepositories,
    logging: LoggingComponents,
): WidgetDependencies {
    val settingsRepository = repositories.settings
    val dependencies = WidgetDependencies(
        glucoseRepository = repositories.glucose,
        settingsRepository = settingsRepository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
        extension = {
            val unit = settingsRepository.observeDisplayUnit().first()
            val levelB = app.levelB.currentWidgetExtension(
                unit,
                glucoseFormatter(app.resources, Locale.getDefault()),
                levelBGlanceLabels(app.resources),
            )
            val locale = Locale.getDefault()
            withWidgetLevelF(
                levelB,
                WidgetLevelFInputs(
                    forecast = { app.forecast.forecast.value },
                    snapshotAt = app.forecast.sources.snapshotAt,
                    nowMs = logging.clock::nowUtcEpochMs,
                    utcOffsetSeconds = logging.clock::currentUtcOffsetSeconds,
                ),
                widgetLevelFLabels(app.resources, locale, readingSummaryDisplay(app.resources, locale, unit)),
            )
        },
    )
    startWidgetRefreshOnLatestReading(app, dependencies, app.sync.backgroundScope)
    app.sync.backgroundScope.launch {
        widgetLevelFTriggers(app.forecast.forecast, app.dataChanges.observeChanges())
            .conflate()
            .collect { refreshWidget(app, dependencies) }
    }
    // The background service refreshes this widget after each tick, so it is wired right after it.
    app.installBackground(logging, dependencies, repositories.meals, repositories.insulin)
    return dependencies
}
