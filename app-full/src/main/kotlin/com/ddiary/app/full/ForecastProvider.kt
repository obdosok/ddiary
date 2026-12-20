package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.diary.DataChange
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.MealReading
import com.ddiary.forecast.ForecastContext
import com.ddiary.forecast.ForecastMeal
import com.ddiary.forecast.ForecastReading
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.GlucoseForecastEngine
import com.ddiary.forecast.SpeedClassPolicy
import com.ddiary.model.ModelSnapshot
import com.ddiary.platform.background.BackgroundJob
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The reads one forecast run makes; each call is one read, so a fake port stands in for the repositories. */
internal class ForecastSources(
    val readingsBetween: (fromMs: Long, toMs: Long) -> Flow<List<GlucoseReading>>,
    val mealsBetween: (fromMs: Long, toMs: Long) -> Flow<List<MealReading>>,
    val snapshotAt: suspend (timeMs: Long, utcOffsetSeconds: Int) -> ModelSnapshot,
)

/**
 * Builds the [ForecastContext] from the diary ports and the `:model` snapshot and runs the one engine instance
 * on every glucose, meal or insulin change and on every background tick (ADR 0014 Section 5; spec 0012).
 * A burst of triggers runs once more, never in parallel; a failed run logs a code and a redacted error only
 * and leaves [forecast] empty (`null`), never an exception for the UI.
 */
internal class ForecastProvider(
    private val changes: Flow<DataChange>,
    private val sources: ForecastSources,
    private val engine: GlucoseForecastEngine,
    private val clock: Clock,
    private val failures: AlertFailureLog,
) : BackgroundJob {
    private val triggers = Channel<Unit>(Channel.CONFLATED)
    private val latest = MutableStateFlow<ForecastResult?>(null)
    private var collector: Job? = null

    /** The latest forecast; `null` until the first run and after a failed run. */
    val forecast: StateFlow<ForecastResult?> = latest

    // Longer than the cadence job's slowest tick, so this job never shortens the cadence.
    override val maxTickIntervalMs: Long = MAX_TICK_INTERVAL_MS

    override suspend fun onTick() {
        triggers.trySend(Unit)
    }

    override fun onStart(scope: CoroutineScope) {
        if (collector?.isActive == true) return
        collector = scope.launch {
            launch { changes.filter { it in TRIGGERS }.collect { triggers.trySend(Unit) } }
            triggers.trySend(Unit)
            // One conflated queue: a burst during a run leaves one pending run, and runs never overlap.
            triggers.receiveAsFlow().collect { run() }
        }
    }

    internal suspend fun run() {
        val outcome = runCatching { compute() }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        if (failure != null) failures.error(RUN_FAILED, failure)
        latest.value = outcome.getOrNull()
    }

    private suspend fun compute(): ForecastResult {
        val nowMs = clock.nowUtcEpochMs()
        val readings = sources.readingsBetween(nowMs - READINGS_WINDOW_MS, nowMs + 1L).first()
        val meals = sources.mealsBetween(nowMs - MEALS_WINDOW_MS, nowMs + 1L).first()
        val snapshot = sources.snapshotAt(nowMs, clock.currentUtcOffsetSeconds())
        val context = ForecastContext(
            nowMs = nowMs,
            readings = readings.map { ForecastReading(it.eventTime.utcEpochMs, it.value.mgDl) }.sortedBy { it.timeMs },
            snapshot = snapshot,
            meals = meals.mapNotNull(::forecastMeal),
        )
        return engine.forecast(context)
    }

    /** A meal without carbohydrates is not model input (spec 0012 rule 4). */
    private fun forecastMeal(reading: MealReading): ForecastMeal? {
        val meal = reading.meal
        val carbs = meal.carbsGrams?.takeIf { it > 0.0 } ?: return null
        val speed = SpeedClassPolicy.classify(
            fatGrams = meal.reportedFatGrams ?: meal.totalMacros.fatGrams,
            proteinGrams = meal.reportedProteinGrams ?: meal.totalMacros.proteinGrams,
        )
        return ForecastMeal(reading.eventTime.utcEpochMs, carbs, speed)
    }

    internal companion object {
        val RUN_FAILED = LogEventCode("forecast.run_failed")
        private val TRIGGERS = setOf(DataChange.GLUCOSE, DataChange.MEAL, DataChange.INSULIN)
        private const val MAX_TICK_INTERVAL_MS = 6 * 60_000L
        private const val READINGS_WINDOW_MS = 60 * 60_000L
        private const val MEALS_WINDOW_MS = 6 * 3_600_000L
    }
}
