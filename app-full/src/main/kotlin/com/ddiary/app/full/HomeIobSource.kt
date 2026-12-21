package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.ExponentialInsulinCurve
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelSnapshotException
import com.ddiary.model.ModelSnapshotService
import com.ddiary.ui.full.home.HomeIobState
import com.ddiary.ui.full.home.IobCurveOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge

/**
 * The Home IOB and COB state: a model snapshot on every insulin or meal change and once a minute (UI spec 0019
 * section 9). One snapshot gives both values; a failed snapshot is [HomeIobState.Failed] for both, never 0;
 * the service already logs its own failures.
 */
internal class HomeIobSource(
    private val snapshots: ModelSnapshotService,
    private val changes: Flow<Unit>,
    private val clock: Clock,
    private val offsets: LocalOffsetResolver,
    private val logger: Logger,
    private val idGenerator: IdGenerator,
) {
    val state: Flow<HomeIobState> get() = states(MINUTE_MS)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun states(refreshMs: Long): Flow<HomeIobState> = flow {
        // A failed change signal or snapshot never ends the stream: the minute refresh keeps Home current.
        val signals = changes.catch { logFailure(it) }
        emitAll(merge(signals, refreshTicks(refreshMs)).mapLatest { snapshotState() })
    }

    private suspend fun snapshotState(): HomeIobState {
        val now = clock.nowUtcEpochMs()
        return runCatching { toState(snapshots.snapshotAt(now, offsets.offsetSecondsAt(now))) }.getOrElse { failure ->
            if (failure is CancellationException || failure is Error) throw failure
            // The service logs its own read failures; anything else is logged here.
            if (failure !is ModelSnapshotException) logFailure(failure)
            HomeIobState.Failed
        }
    }

    private fun logFailure(cause: Throwable) {
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = HOME_IOB_FAILED,
                error = RedactedError.from(cause),
            ),
        )
    }

    private fun refreshTicks(refreshMs: Long): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(refreshMs)
        }
    }

    private companion object {
        val HOME_IOB_FAILED = LogEventCode("model.home_iob_failed")
        const val MINUTE_MS = 60_000L
    }
}

/** The curve origin comes from the doses that still contribute: any default curve makes it default. */
internal fun toState(snapshot: ModelSnapshot): HomeIobState {
    val contributing = snapshot.bolusDoses.filter { dose ->
        dose.units > 0.0 &&
            snapshot.curveFor(dose.insulinId).remaining((snapshot.timeMs - dose.timeMs) / MS_PER_MINUTE) > 0.0
    }
    val allManual = contributing.isNotEmpty() && contributing.all { snapshot.isManualCurve(it.insulinId) }
    val curve = if (allManual) IobCurveOrigin.MANUAL else IobCurveOrigin.DEFAULT
    return HomeIobState.Measured(snapshot.iobUnits, curve, snapshot.cobGrams)
}

private fun ModelSnapshot.isManualCurve(insulinId: String): Boolean {
    val default = DefaultInsulinCurves.forCatalogId(insulinId, InsulinCategory.BOLUS) as? ExponentialInsulinCurve
    val curve = curveFor(insulinId) as? ExponentialInsulinCurve
    if (default == null || curve == null) return false
    return curve.peakMinutes != default.peakMinutes || curve.durationMinutes != default.durationMinutes
}

private const val MS_PER_MINUTE = 60_000.0

private const val DAY_MS = 86_400_000L
private const val WATCH_BEHIND_DAYS = 7
private const val WATCH_SPAN_DAYS = 9

/** Emits whenever a dose or a meal in the model's window changes; the window is fixed when collection starts. */
internal fun diaryChanges(insulin: InsulinRangeReadRepository, meals: MealRepository, clock: Clock): Flow<Unit> = flow {
    val from = clock.nowUtcEpochMs() - WATCH_BEHIND_DAYS * DAY_MS
    val to = from + WATCH_SPAN_DAYS * DAY_MS
    emitAll(merge(insulin.observeDosesBetween(from, to).map { }, meals.observeMealsBetween(from, to).map { }))
}
