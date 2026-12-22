package com.ddiary.app.full

import com.ddiary.diary.MealRepository
import com.ddiary.insights.RunGlucoseAlertsUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import kotlinx.coroutines.flow.first

/** The Level B glucose alerts as a background job; `full` only, `store` has no such job (T11.50). */
internal fun DdiaryApplication.glucoseAlertJob(
    logging: LoggingComponents,
    widget: WidgetDependencies,
    mealRepository: MealRepository,
): GlucoseAlertJob {
    val failures = AlertFailureLog(logging.logger, logging.clock, logging.idGenerator)
    val settings = SharedPreferencesLevelBSettingsStore(this, onInvalidAlertSettings = {
        failures.warn(AlertFailureLog.SETTINGS_INVALID_FALLBACK)
    })
    val run = RunGlucoseAlertsUseCase(
        widget.glucoseRepository,
        mealRepository,
        levelB.observeTargetRange,
        settings::observeAlertSettings,
        logging.clock,
    )
    glucoseAlerts = run
    return GlucoseAlertJob(
        changes = dataChanges.observeChanges(),
        alerts = run::invoke,
        notifier = AndroidAlertNotifier(
            this,
            failures,
            vibrationOnly = { settings.observeAlertSettings().first().vibrationOnly },
            displayUnit = { widget.settingsRepository.observeDisplayUnit().first() },
        ),
        failures = failures,
        hypoAlert = hypoAlertState,
    )
}
