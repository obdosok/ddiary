package com.ddiary.diary

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private const val ONE_MILLISECOND = 1L

/**
 * Observes the standard-visible glucose readings and visible events (non-air-shot doses and
 * meals) of the chart window `[fromUtcEpochMs, toUtcEpochMs]` inclusive, each ordered by event
 * time then id; `IMPLAUSIBLE` readings and air shots are excluded defensively and
 * `LO`/`HI`/`OUT_OF_RANGE` readings stay visible (docs/specs/0004-diary.md, UI spec 0006).
 * The three bounded range reads keep the same visibility; their exclusive upper bound is shifted
 * by one millisecond (clamped at [Long.MAX_VALUE]) to keep the inclusive contract.
 */
class ObserveChartWindowUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
) {
    operator fun invoke(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<ChartWindow> {
        val exclusiveTo = if (toUtcEpochMs == Long.MAX_VALUE) Long.MAX_VALUE else toUtcEpochMs + ONE_MILLISECOND
        val readingsFlow = glucoseRepository.observeReadingsBetween(fromUtcEpochMs, exclusiveTo)
        val dosesFlow = insulinRepository.observeDosesBetween(fromUtcEpochMs, exclusiveTo)
        val mealsFlow = mealRepository.observeMealsBetween(fromUtcEpochMs, exclusiveTo)
        return combine(readingsFlow, dosesFlow, mealsFlow) { readings, doses, meals ->
            ChartWindow(
                readings = readings
                    .filter {
                        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                            it.eventTime.utcEpochMs in fromUtcEpochMs..toUtcEpochMs
                    }
                    .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
                doses = doses
                    .filter { !it.isAirShot && it.eventTime.utcEpochMs in fromUtcEpochMs..toUtcEpochMs }
                    .sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id }),
                meals = meals
                    .filter { it.eventTime.utcEpochMs in fromUtcEpochMs..toUtcEpochMs }
                    .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
            )
        }
    }
}
