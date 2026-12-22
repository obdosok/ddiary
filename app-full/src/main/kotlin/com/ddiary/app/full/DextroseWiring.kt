package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.forecast.DextroseReading
import com.ddiary.forecast.ForecastPoint
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.TrendArrow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** The dextrose row's controller and the tablet-weight store the Settings row edits (UI spec 0014, T10.85). */
internal class DextroseWiring(val controller: DextroseRowController, val store: LevelBSettingsStore)

private const val TICK_MS = 15_000L
private const val STOP_AFTER_MS = 5_000L
private val FALLING = setOf(TrendArrow.FALLING, TrendArrow.FALLING_FAST, TrendArrow.FALLING_VERY_FAST)

/** `LO` has no number, so it maps to a null value; an implausible reading never reaches the row. */
internal fun GlucoseReading?.toDextroseReading(): DextroseReading? = when {
    this == null || status == GlucosePlausibilityStatus.IMPLAUSIBLE -> null
    status == GlucosePlausibilityStatus.LO -> DextroseReading(null, eventTime.utcEpochMs)
    else -> DextroseReading(value, eventTime.utcEpochMs)
}

internal fun GlucoseTrend?.isFalling(): Boolean = this?.arrow in FALLING

internal fun ForecastState.points(): List<ForecastPoint> = (this as? ForecastState.Ready)?.result?.points.orEmpty()

internal fun DdiaryApplication.dextroseWiring(): DextroseWiring {
    val store = SharedPreferencesLevelBSettingsStore(this)
    val clock: Clock = logging.clock
    val inputs: Flow<DextroseInputs> = combine(
        composer.glucoseRepository.observeLatestReading(),
        levelB.observeGlucoseTrend(),
        forecast.forecast,
    ) { reading, trend, forecastState ->
        DextroseInputs(reading.toDextroseReading(), trend.isFalling(), forecastState.points())
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val controller = DextroseRowController(
        scope = scope,
        sources = DextroseSources(
            inputs = inputs,
            weight = store.observeDextroseTabletGrams(),
            saveWeight = store::saveDextroseTabletGrams,
            ticks = flow {
                while (true) {
                    emit(Unit)
                    delay(TICK_MS)
                }
            },
            // Only an open Home needs the row, so the ticks and the queries stop in the background.
            started = SharingStarted.WhileSubscribed(STOP_AFTER_MS),
        ),
        meals = ServiceDextroseMeals(
            composer.mealEntryService,
            composer.mealRepository,
            composer.deleteRecord,
            logging.idGenerator,
        ),
        clock = clock,
        failures = AlertFailureLog(logging.logger, clock, logging.idGenerator),
        mealName = getString(com.ddiary.ui.full.R.string.full_dextrose_title),
    )
    return DextroseWiring(controller, store)
}
