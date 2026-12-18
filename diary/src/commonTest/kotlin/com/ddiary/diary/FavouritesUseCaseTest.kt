package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class FavouritesUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val idGenerator = SequentialIdGenerator()
    private val favourites = FakeFavouriteRepository()
    private val meals = FakeMealRepository()
    private val useCase = FavouritesUseCase(favourites, meals, clock, idGenerator, logger)
    private val traceId = TraceId("trace-1")

    @Test
    fun pinsAComponentAsOneComponentFavourite() = runTest {
        useCase.pinComponent(oats, traceId)

        val expected = Favourite(
            kind = FavouriteKind.COMPONENT,
            name = "Oats",
            components = listOf(oats),
            portionFactor = 1.0,
            pinnedAtMs = clock.epochMs,
        )
        assertEquals(listOf(expected), favourites.observeFavourites().first())
        assertEquals(listOf("id-1"), favourites.savedIds)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun pinningAComponentAgainReplacesItAndUpdatesItsPinTime() = runTest {
        useCase.pinComponent(oats, traceId)
        clock.epochMs += 5_000
        val updated = oats.copy(unitCount = 3.0)

        useCase.pinComponent(updated, traceId)

        assertEquals(
            listOf(
                Favourite(
                    kind = FavouriteKind.COMPONENT,
                    name = "Oats",
                    components = listOf(updated),
                    portionFactor = 1.0,
                    pinnedAtMs = clock.epochMs,
                ),
            ),
            favourites.observeFavourites().first(),
        )
        assertEquals(1, favourites.storedIds().size)
    }

    @Test
    fun pinningAMealCopiesTextComponentsUnscaledAndFactor() = runTest {
        val rawCount = 0.333333333333
        val meal = MealReading(
            id = "meal-1",
            meal = MealRecord(
                text = "  Oats & nuts  ",
                components = listOf(oats, nuts.copy(unitCount = rawCount)),
                source = SourceId.MANUAL,
                portionFactor = 1.5,
            ),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 3_600),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(meal)

        useCase.pinMeal(meal.id, traceId)

        val favourite = favourites.observeFavourites().first().single()
        assertEquals(FavouriteKind.MEAL, favourite.kind)
        assertEquals("  Oats & nuts  ", favourite.name)
        assertEquals(meal.meal.components, favourite.components)
        assertEquals(listOf(2.0, rawCount), favourite.components.map { it.unitCount })
        assertEquals(1.5, favourite.portionFactor)
        assertEquals(clock.epochMs, favourite.pinnedAtMs)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun aTextlessMealFavouriteIsNamedByItsComponentsJoinedWithComma() = runTest {
        val meal = MealReading(
            id = "meal-1",
            meal = MealRecord(
                text = "   ",
                components = listOf(rice, egg),
                source = SourceId.MANUAL,
                portionFactor = 1.25,
            ),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 3_600),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(meal)

        useCase.pinMeal(meal.id, traceId)

        val favourite = favourites.observeFavourites().first().single()
        assertEquals("Rice, Egg", favourite.name)
        assertEquals(listOf(rice, egg), favourite.components)
        assertEquals(1.25, favourite.portionFactor)
    }

    @Test
    fun twoTextlessMealsWithDifferentComponentsBecomeTwoFavourites() = runTest {
        val first = MealReading(
            id = "meal-1",
            meal = MealRecord(text = "", components = listOf(rice, egg), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        val second = MealReading(
            id = "meal-2",
            meal = MealRecord(text = "", components = listOf(oats), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 30_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(first)
        meals.insertManual(second)

        useCase.pinMeal(first.id, traceId)
        clock.epochMs += 1_000
        useCase.pinMeal(second.id, traceId)

        val observed = favourites.observeFavourites().first()
        assertEquals(listOf("Oats", "Rice, Egg"), observed.map { it.name })
        assertEquals(2, favourites.storedIds().size)
    }

    @Test
    fun pinningAZeroComponentMealIsRefusedWithoutSavingOrLogging() = runTest {
        val titleOnly = MealReading(
            id = "title-only",
            meal = MealRecord(text = "Mystery stew", components = emptyList(), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(titleOnly)

        val error = assertFailsWith<DomainError.Validation> { useCase.pinMeal(titleOnly.id, traceId) }

        assertEquals(DomainError.Field.MEAL_COMPONENTS, error.field)
        assertTrue(favourites.observeFavourites().first().isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun pinningAMissingOrDeletedMealThrowsNotFoundWithoutSaving() = runTest {
        assertFailsWith<DomainError.NotFound> {
            useCase.pinMeal("missing", traceId)
        }
        val meal = MealReading(
            id = "meal-1",
            meal = MealRecord(text = "Toast", components = listOf(oats), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(meal)
        meals.softDelete(meal.id, clock.epochMs)

        assertFailsWith<DomainError.NotFound> {
            useCase.pinMeal(meal.id, traceId)
        }

        assertTrue(favourites.observeFavourites().first().isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun unpinRemovesTheMatchingKindAndNameAndObservesNewestFirst() = runTest {
        useCase.pinComponent(oats, traceId)
        clock.epochMs += 1_000
        useCase.pinComponent(nuts, traceId)
        clock.epochMs += 1_000
        useCase.pinComponent(oats.copy(unitCount = 4.0), traceId)

        assertEquals(listOf("Oats", "Nuts"), useCase.observeFavourites().first().map { it.name })

        useCase.unpin(FavouriteKind.COMPONENT, "  nuts  ", traceId)

        assertEquals(listOf("Oats"), useCase.observeFavourites().first().map { it.name })
        assertEquals(listOf(FavouriteKind.COMPONENT to "  nuts  "), favourites.unpinned)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun wrapsComponentSaveFailureAndLogsOneRedactedErrorWithTheTraceId() = runTest {
        val cause = IllegalStateException("save secret-value Oats failed")
        favourites.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase.pinComponent(oats, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.favourite_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertEquals(1, record.repeatCount)
        assertEquals(clock.epochMs, record.utcEpochMs)
        val rendered = record.toString()
        assertFalse(rendered.contains("Oats"), rendered)
        assertFalse(rendered.contains("secret-value"), rendered)
        assertTrue(favourites.observeFavourites().first().isEmpty())
    }

    @Test
    fun wrapsMealReadAndSaveFailuresWithTheSameEventCodeLoggedOnceEach() = runTest {
        val meal = MealReading(
            id = "meal-1",
            meal = MealRecord(text = "Toast", components = listOf(oats), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(meal)
        val readCause = IllegalStateException("read failed")
        meals.failure = readCause

        val readError = assertFailsWith<DomainError.Storage> {
            useCase.pinMeal(meal.id, traceId)
        }
        assertSame(readCause, readError.cause)
        assertEquals(traceId, logger.records.single().traceId)
        assertEquals("diary.favourite_write_failed", logger.records.single().eventCode.value)

        meals.failure = null
        val saveCause = IllegalStateException("save failed")
        favourites.failure = saveCause
        val saveError = assertFailsWith<DomainError.Storage> {
            useCase.pinMeal(meal.id, traceId)
        }
        assertSame(saveCause, saveError.cause)
        assertEquals(2, logger.records.size)
        assertEquals(traceId, logger.records.last().traceId)
        assertTrue(favourites.observeFavourites().first().isEmpty())
    }

    @Test
    fun wrapsUnpinFailureAndLogsOnceWithTheTraceId() = runTest {
        val cause = IllegalStateException("unpin failed")
        favourites.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase.unpin(FavouriteKind.COMPONENT, "Oats", traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals("diary.favourite_write_failed", record.eventCode.value)
    }

    @Test
    fun rethrowsCancellationAndErrorUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        favourites.failure = cancellation
        val pinCancellation = assertFailsWith<CancellationException> {
            useCase.pinComponent(oats, traceId)
        }
        assertSame(cancellation, pinCancellation)
        val unpinCancellation = assertFailsWith<CancellationException> {
            useCase.unpin(FavouriteKind.COMPONENT, "Oats", traceId)
        }
        assertSame(cancellation, unpinCancellation)

        val fatal = Error("fatal")
        favourites.failure = fatal
        val thrownError = assertFailsWith<Error> {
            useCase.pinComponent(oats, traceId)
        }
        assertSame(fatal, thrownError)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rethrowsCancellationFromTheMealReadUnlogged() = runTest {
        val meal = MealReading(
            id = "meal-1",
            meal = MealRecord(text = "Toast", components = listOf(oats), source = SourceId.MANUAL),
            eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
            externalId = null,
            updatedAtMs = clock.epochMs,
        )
        meals.insertManual(meal)
        val cancellation = CancellationException("cancelled")
        meals.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            useCase.pinMeal(meal.id, traceId)
        }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
    }

    private companion object {
        val oats = MealComponent(
            name = "Oats",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
            gramsPerUnit = 40.0,
            texture = MealTexture.SOFT,
            isDish = false,
            macroSource = MacroSource.MANUAL,
        )
        val nuts = MealComponent(
            name = "Nuts",
            naturalUnit = NaturalUnit.fromCode("handful"),
            unitCount = 1.5,
            macrosPerUnit = Macronutrients(carbsGrams = 5.0, proteinGrams = 4.0, fatGrams = 12.0),
            gramsPerUnit = 30.0,
            texture = MealTexture.SOLID,
            isDish = true,
            macroSource = MacroSource.LIBRARY,
        )
        val rice = MealComponent(
            name = "Rice",
            naturalUnit = NaturalUnit.G,
            unitCount = 100.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.28, proteinGrams = 0.027, fatGrams = 0.003),
            gramsPerUnit = 1.0,
            texture = MealTexture.SOLID,
            isDish = false,
            macroSource = MacroSource.LIBRARY,
        )
        val egg = MealComponent(
            name = "Egg",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.5, proteinGrams = 6.3, fatGrams = 5.3),
            gramsPerUnit = 50.0,
            texture = MealTexture.SOFT,
            isDish = false,
            macroSource = MacroSource.LIBRARY,
        )
    }
}
