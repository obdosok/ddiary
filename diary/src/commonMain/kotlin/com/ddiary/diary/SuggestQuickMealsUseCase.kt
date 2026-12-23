package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealDraft
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The idle meal form's one "Repeat" list: favourites (at most two unless fewer other rows exist), then past meals
 * eaten at least twice within two hours of the current local time of day over the last 30 days (at most three, most
 * frequent first), then the newest remaining past meals; one row per distinct meal key (docs/specs/0004-diary.md).
 * Uses only names, components and times; never glucose or insulin (Level A).
 */
class SuggestQuickMealsUseCase(
    private val favourites: FavouriteRepository,
    private val meals: MealRepository,
    private val clock: Clock,
) {
    private val repeatMeal = RepeatMealUseCase(clock)

    fun observe(): Flow<List<QuickMeal>> =
        combine(favourites.observeFavourites(), meals.observeLatestMeals(READ_LIMIT)) { pinned, latest ->
            val pinnedKeys = pinned.map { Favourite.nameKey(it.name) }.toSet()
            val meals = latest
                .filter { it.chipName().isNotEmpty() && Favourite.nameKey(it.chipName()) !in pinnedKeys }
                .sortedWith(compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id })
                .distinctBy { it.distinctKey() }
            // Twin rows are one: each distinct meal points at its twin group, whose newest meal is the row.
            val twins = meals.associate { it.distinctKey() to it.twinKey() }
            val past = meals.distinctBy { it.twinKey() }
            val usual = usualMeals(latest, past, twins)
            val usualKeys = usual.map { it.first.distinctKey() }.toSet()
            val others = usual.map { (reading, count) -> pastMealRow(reading, QuickMealReason.USUAL_TIME, count) } +
                past.filter { it.distinctKey() !in usualKeys }.map { pastMealRow(it, QuickMealReason.RECENT, 0) }
            val favouriteCount = maxOf(MAX_FAVOURITES, MAX_ROWS - others.size)
            val shownFavourites = pinned.take(favouriteCount).map { favouriteRow(it) }
            (shownFavourites + others).take(MAX_ROWS)
        }

    /** The newest reading of each meal eaten in the window at least twice, with its count, most frequent first. */
    private fun usualMeals(
        latest: List<MealReading>,
        past: List<MealReading>,
        twins: Map<String, TwinKey>,
    ): List<Pair<MealReading, Int>> {
        val nowMs = clock.nowUtcEpochMs()
        val nowSecondOfDay = secondOfDay(EventTime(nowMs, clock.currentUtcOffsetSeconds()))
        val counts = latest
            .filter { it.eventTime.utcEpochMs in (nowMs - WINDOW_DAYS_MS)..nowMs }
            .filter { circularGap(secondOfDay(it.eventTime), nowSecondOfDay) <= HALF_WINDOW_SECONDS }
            .mapNotNull { twins[it.distinctKey()] }
            .groupingBy { it }
            .eachCount()
        return past.filter { counts.getOrDefault(it.twinKey(), 0) >= MIN_USUAL_COUNT }
            .map { it to counts.getValue(it.twinKey()) }
            .sortedByDescending { it.second }
            .take(MAX_USUAL)
    }

    /** Same name and same carbs in whole grams, or both without carbs (docs/specs/0004-diary.md). */
    private data class TwinKey(val name: String, val wholeCarbs: Long?)

    private fun MealReading.twinKey() = TwinKey(Favourite.nameKey(chipName()), meal.carbsGrams?.roundToLong())

    private fun favouriteRow(favourite: Favourite): QuickMeal = with(favourite) {
        val draft = RepeatMealDraft(
            text = name,
            eventTime = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds()),
            components = components.map { it.toRepeatComponent() },
            portionFactor = portionFactor,
            duration = null,
        )
        val carbs = components.takeIf { it.isNotEmpty() }
            ?.let { MealDraft(name = null, components = it, portionFactor = portionFactor).totalMacros.carbsGrams }
        QuickMeal(
            name = name,
            carbsGrams = carbs,
            reason = QuickMealReason.FAVOURITE,
            eventTime = null,
            draft = draft,
        )
    }

    private fun pastMealRow(reading: MealReading, reason: QuickMealReason, usualCount: Int) = QuickMeal(
        name = reading.chipName(),
        carbsGrams = reading.meal.carbsGrams,
        reason = reason,
        eventTime = reading.eventTime,
        draft = repeatMeal.repeat(reading),
        usualCount = usualCount,
    )

    private companion object {
        const val READ_LIMIT = 300L
        const val MAX_ROWS = 5
        const val MAX_FAVOURITES = 2
        const val MAX_USUAL = 3
        const val MIN_USUAL_COUNT = 2
        const val MILLIS_PER_SECOND = 1_000L
        const val SECONDS_PER_DAY = 86_400L
        const val HALF_WINDOW_SECONDS = 7_200L
        const val WINDOW_DAYS_MS = 30L * SECONDS_PER_DAY * MILLIS_PER_SECOND

        // The meal's own stored offset decides its local time of day.
        fun secondOfDay(time: EventTime): Long =
            (time.utcEpochMs.floorDiv(MILLIS_PER_SECOND) + time.utcOffsetSeconds).mod(SECONDS_PER_DAY)

        fun circularGap(a: Long, b: Long): Long = abs(a - b).let { min(it, SECONDS_PER_DAY - it) }
    }
}
