package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealDraft
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The chips of an idle meal form: favourites first, then past meals ranked by how often a meal with the same key
 * was eaten within two hours of the current local time of day over the last 30 days (docs/specs/0004-diary.md).
 * Uses only names, components and times; never glucose or insulin (Level A).
 */
class SuggestQuickMealsUseCase(
    private val favourites: FavouriteRepository,
    private val meals: MealRepository,
    private val clock: Clock,
) {
    private val repeatMeal = RepeatMealUseCase(clock)

    /**
     * The chips and the Recent rows of one read. Recent skips every meal the shown chips already show, by the same
     * distinct key (past meals) or name key (favourites), so it still returns up to three rows.
     */
    fun observe(): Flow<MealFormSuggestions> =
        combine(favourites.observeFavourites(), meals.observeLatestMeals(READ_LIMIT)) { pinned, latest ->
            val shownFavourites = pinned.map { favouriteChip(it) }.take(MAX_CHIPS)
            val shownPast = rankedPastMeals(latest, pinned).take(MAX_CHIPS - shownFavourites.size)
            MealFormSuggestions(
                chips = shownFavourites + shownPast.map { pastMealChip(it) },
                recent = recentMeals(latest, shownFavourites, shownPast),
            )
        }

    private fun recentMeals(
        latest: List<MealReading>,
        shownFavourites: List<QuickMeal>,
        shownPast: List<MealReading>,
    ): List<MealReading> {
        val pastKeys = shownPast.map { it.distinctKey() }.toSet()
        val favouriteKeys = shownFavourites.map { Favourite.nameKey(it.name) }.toSet()
        return latest
            .sortedWith(compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id })
            .filter {
                it.chipName().isNotEmpty() &&
                    it.distinctKey() !in pastKeys &&
                    Favourite.nameKey(it.chipName()) !in favouriteKeys
            }
            .distinctBy { it.distinctKey() }
            .take(RECENT_LIMIT)
    }

    private fun rankedPastMeals(latest: List<MealReading>, pinned: List<Favourite>): List<MealReading> {
        val nowMs = clock.nowUtcEpochMs()
        val nowSecondOfDay = secondOfDay(EventTime(nowMs, clock.currentUtcOffsetSeconds()))
        val pinnedKeys = pinned.map { Favourite.nameKey(it.name) }.toSet()
        val recent = latest.filter {
            it.eventTime.utcEpochMs in (nowMs - WINDOW_DAYS_MS)..nowMs && it.chipName().isNotEmpty()
        }
        return recent.groupBy { it.distinctKey() }.values
            .map { group ->
                val newest = group.maxWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
                val usual = group.count {
                    circularGap(secondOfDay(it.eventTime), nowSecondOfDay) <= HALF_WINDOW_SECONDS
                }
                Ranked(newest, usual)
            }
            .filter { it.usualCount > 0 && Favourite.nameKey(it.reading.chipName()) !in pinnedKeys }
            .sortedWith(
                compareByDescending<Ranked> { it.usualCount }
                    .thenByDescending { it.reading.eventTime.utcEpochMs }
                    .thenByDescending { it.reading.id },
            )
            .map { it.reading }
    }

    private fun favouriteChip(favourite: Favourite): QuickMeal = with(favourite) {
        val draft = RepeatMealDraft(
            text = name,
            eventTime = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds()),
            components = components.map { it.toRepeatComponent() },
            portionFactor = portionFactor,
            duration = null,
        )
        val carbs = MealDraft(name = null, components = components, portionFactor = portionFactor)
        QuickMeal(name = name, carbsGrams = carbs.totalMacros.carbsGrams, isFavourite = true, draft = draft)
    }

    private fun pastMealChip(reading: MealReading) = QuickMeal(
        name = reading.chipName(),
        carbsGrams = reading.meal.carbsGrams,
        isFavourite = false,
        draft = repeatMeal.repeat(reading),
    )

    private class Ranked(val reading: MealReading, val usualCount: Int)

    private companion object {
        const val READ_LIMIT = 300L
        const val MAX_CHIPS = 6
        const val RECENT_LIMIT = 3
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
