package com.ddiary.app.full

import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.diary.SettingsRepository
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.startWidgetRefreshOnLatestReading
import com.ddiary.ui.full.home.levelBGlanceLabels
import java.util.Locale
import kotlinx.coroutines.flow.first

/** Wires the home-screen widget to the shared repositories and refreshes it on every new reading. */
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
            app.levelB.currentWidgetExtension(
                unit,
                glucoseFormatter(app.resources, Locale.getDefault()),
                levelBGlanceLabels(app.resources),
            )
        },
    )
    startWidgetRefreshOnLatestReading(app, dependencies, app.sync.backgroundScope)
    // The background service refreshes this widget after each tick, so it is wired right after it.
    app.installBackground(logging, dependencies, repositories.meals, repositories.insulin)
    return dependencies
}
