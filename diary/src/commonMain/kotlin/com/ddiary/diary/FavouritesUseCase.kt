package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.flow.Flow

/**
 * Pins components and saved meals as favourites, unpins them, and observes the list newest pin
 * first (docs/specs/0004-diary.md). A meal favourite copies its name (the meal text, or the
 * component names joined with `, ` when the text is blank), components unscaled, and portion factor;
 * a meal with zero components (title-only) is refused with `DomainError.Validation` (D186);
 * storage failures are logged once redacted with the caller's `TraceId` (ADR 0008).
 */
class FavouritesUseCase(
    private val favourites: FavouriteRepository,
    private val meals: MealRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    fun observeFavourites(): Flow<List<Favourite>> = favourites.observeFavourites()

    suspend fun pinComponent(component: MealComponent, traceId: TraceId) {
        val favourite = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = component.name,
            components = listOf(component),
            portionFactor = 1.0,
            pinnedAtMs = clock.nowUtcEpochMs(),
        )
        val id = idGenerator.nextId()
        persistRecordWrite(traceId, clock, logger, FAVOURITE_WRITE_FAILED) {
            favourites.save(id, favourite)
        }
    }

    suspend fun pinMeal(id: String, traceId: TraceId) {
        val reading = persistRecordWrite(traceId, clock, logger, FAVOURITE_WRITE_FAILED) {
            meals.findActiveById(id)
        } ?: throw DomainError.NotFound()
        if (reading.meal.components.isEmpty()) throw DomainError.Validation(DomainError.Field.MEAL_COMPONENTS)
        val favourite = Favourite(
            kind = FavouriteKind.MEAL,
            name = mealFavouriteName(reading),
            components = reading.meal.components,
            portionFactor = reading.meal.portionFactor,
            pinnedAtMs = clock.nowUtcEpochMs(),
        )
        val favouriteId = idGenerator.nextId()
        persistRecordWrite(traceId, clock, logger, FAVOURITE_WRITE_FAILED) {
            favourites.save(favouriteId, favourite)
        }
    }

    suspend fun unpin(kind: FavouriteKind, name: String, traceId: TraceId) {
        persistRecordWrite(traceId, clock, logger, FAVOURITE_WRITE_FAILED) {
            favourites.unpin(kind, name)
        }
    }

    private fun mealFavouriteName(reading: MealReading): String =
        mealTextOrAuto(reading.meal.text, reading.meal.components.map { it.name })

    private companion object {
        val FAVOURITE_WRITE_FAILED = LogEventCode("diary.favourite_write_failed")
    }
}
