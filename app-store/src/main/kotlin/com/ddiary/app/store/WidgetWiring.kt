package com.ddiary.app.store

import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.SettingsRepository
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.startWidgetRefreshOnLatestReading

/** Wires the home-screen widget to the shared repositories and refreshes it on every new reading. */
internal fun widgetWiring(
    app: DdiaryApplication,
    glucoseRepository: GlucoseRepository,
    settingsRepository: SettingsRepository,
    logging: LoggingComponents,
): WidgetDependencies {
    val dependencies = WidgetDependencies(
        glucoseRepository = glucoseRepository,
        settingsRepository = settingsRepository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    )
    startWidgetRefreshOnLatestReading(app, dependencies, app.sync.backgroundScope)
    return dependencies
}
