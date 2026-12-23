package com.ddiary.model

import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Builds a [ModelSnapshot] from one read of the diary and the model profile (spec 0011 Behavior 11).
 * [glucoseBetween] is the `:diary` glucose range read `[from, to)`, which includes manual readings.
 */
class ModelSnapshotService(
    private val insulin: InsulinRangeReadRepository,
    private val meals: MealRepository,
    private val glucoseBetween: (fromUtcEpochMs: Long, toUtcEpochMs: Long) -> Flow<List<GlucoseReading>>,
    private val profile: ModelProfileRepository,
    logger: Logger,
    private val idGenerator: IdGenerator,
) {
    private val reads = GuardedReads(logger)

    /** [utcOffsetSeconds] defines the local days of the TDD window; [timeMs] is the evaluation time. */
    suspend fun snapshotAt(timeMs: Long, utcOffsetSeconds: Int): ModelSnapshot {
        val traceId = TraceId(idGenerator.nextId())
        val records = reads.diary(traceId, timeMs) {
            val from = localDayStartMs(timeMs, utcOffsetSeconds) - WINDOW_DAYS * MS_PER_DAY
            insulin.observeDosesBetween(from, timeMs + AHEAD_MS).first()
        }
        val mealReadings = reads.diary(traceId, timeMs) {
            meals.observeMealsBetween(timeMs - MEAL_WINDOW_MS, timeMs + 1).first()
        }
        val glucose = reads.diary(traceId, timeMs) {
            glucoseBetween(timeMs - MEAL_WINDOW_MS - GLUCOSE_LEAD_MS, timeMs + 1).first()
                .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                .map { GlucosePoint(it.eventTime.utcEpochMs, it.value.mgDl) }
        }
        val (parameters, defaults, curveFor) = reads.profile(traceId, timeMs) {
            val stored = profile.observe().first()
            val timings = profile.observeManualTimings().first()
            val doses = records.map { InsulinDose(it.eventTime.utcEpochMs, it.dose.units, it.isAirShot) }
            val isfDefault = IsfDefaults.fromTotalDailyDose(doses, timeMs, utcOffsetSeconds)
            val (resolved, defaultSet) = resolveProfileParameters(stored, isfDefault)
            Triple(resolved, defaultSet, curves(timings))
        }
        val timeline = MealTimeline.of(
            mealReadings.map { TimedMeal(it.eventTime.utcEpochMs, it.meal) },
            glucose,
            timeMs + FORECAST_AHEAD_MS,
            parameters.gastricEmptying.coefficients(),
        )
        val bolusDoses = records
            .filter { it.category == InsulinCategory.BOLUS && !it.isAirShot }
            .map { BolusDose(it.eventTime.utcEpochMs, it.dose.units, it.insulinId) }
        return ModelSnapshot(
            timeMs = timeMs,
            parameters = parameters,
            curveFor = curveFor,
            bolusDoses = bolusDoses,
            iobUnits = InsulinOnBoard.at(timeMs, bolusDoses, curveFor),
            cobGrams = timeline.appearance.onBoardAt(timeMs),
            carbAppearance = timeline.appearance,
            mealTimings = timeline.timings,
            defaults = defaults,
        )
    }

    /** Doses are bolus by their record category; the catalog category never reaches a curve (spec 0011 B11). */
    private fun curves(timings: List<ManualInsulinTiming>): (String) -> InsulinActionCurve {
        val manual = timings.associate {
            it.insulinId to ExponentialInsulinCurve(it.peakMinutes, it.durationMinutes, delayMinutes = 0.0)
        }
        return { id ->
            manual[id] ?: DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS)
        }
    }

    private fun localDayStartMs(timeMs: Long, utcOffsetSeconds: Int): Long {
        val offsetMs = utcOffsetSeconds * MS_PER_SECOND
        return (timeMs + offsetMs).floorDiv(MS_PER_DAY) * MS_PER_DAY - offsetMs
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
        const val MS_PER_DAY = 86_400_000L
        const val WINDOW_DAYS = 7L
        const val AHEAD_MS = MS_PER_DAY
        const val MEAL_WINDOW_MS = 8 * 3_600_000L
        const val GLUCOSE_LEAD_MS = 25 * 60_000L
        const val FORECAST_AHEAD_MS = 240 * 60_000L
    }
}
