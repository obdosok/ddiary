package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealDraft
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The idle meal form's one "Repeat" list: favourites (at most two unless fewer other rows exist), then past meals
 * eaten within two hours of the current local time of day over the last 30 days by how often, then the newest
 * remaining past meals; one row per distinct meal key (docs/specs/0004-diary.md).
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
            val past = latest
                .filter { it.chipName().isNotEmpty() && Favourite.nameKey(it.chipName()) !in pinnedKeys }
                .sortedWith(compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id })
                .distinctBy { it.distinctKey() }
            val usual = usualMeals(latest, past)
            val usualKeys = usual.map { it.distinctKey() }.toSet()
            val others = usual.map { pastMealRow(it, QuickMealReason.USUAL_TIME) } +
                past.filter { it.distinctKey() !in usualKeys }.map { pastMealRow(it, QuickMealReason.RECENT) }
            val favouriteCount = maxOf(MAX_FAVOURITES, MAX_ROWS - others.size)
            val shownFavourites = pinned.take(favouriteCount).map { favouriteRow(it) }
            (shownFavourites + others).take(MAX_ROWS)
        }

    /** The newest reading of each distinct meal with a reading inside the window, most frequent first. */
    private fun usualMeals(latest: List<MealReading>, past: List<MealReading>): List<MealReading> {
        val nowMs = clock.nowUtcEpochMs()
        val nowSecondOfDay = secondOfDay(EventTime(nowMs, clock.currentUtcOffsetSeconds()))
        val counts = latest
            .filter { it.eventTime.utcEpochMs in (nowMs - WINDOW_DAYS_MS)..nowMs }
            .filter { circularGap(secondOfDay(it.eventTime), nowSecondOfDay) <= HALF_WINDOW_SECONDS }
            .groupingBy { it.distinctKey() }
            .eachCount()
        return past.filter { it.distinctKey() in counts }
            .sortedByDescending { counts.getValue(it.distinctKey()) }
    }

    private fun favouriteRow(favourite: Favourite): QuickMeal = with(favourite) {
        val draft = RepeatMealDraft(
            text = name,
            eventTime = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds()),
            components = components.map { it.toRepeatComponent() },
            portionFactor = portionFactor,
            duration = null,
        )
        val carbs = MealDraft(name = null, components = components, portionFactor = portionFactor)
        QuickMeal(
            name = name,
            carbsGrams = carbs.totalMacros.carbsGrams,
            reason = QuickMealReason.FAVOURITE,
            eventTime = null,
            draft = draft,
        )
    }

    private fun pastMealRow(reading: MealReading, reason: QuickMealReason) = QuickMeal(
        name = reading.chipName(),
        carbsGrams = reading.meal.carbsGrams,
        reason = reason,
        eventTime = reading.eventTime,
        draft = repeatMeal.repeat(reading),
    )

    private companion object {
        const val READ_LIMIT = 300L
        const val MAX_ROWS = 5
        const val MAX_FAVOURITES = 2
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
