package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class MealEntryServiceManualTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val repository = FakeMealRepository()
    private val service = MealEntryService(repository, clock, idGenerator, logger)
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7_200)
    private val oats = MealComponent(
        name = "Oats",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
    )
    private val berries = MealComponent(
        name = "Berries",
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.08, proteinGrams = 0.01, fatGrams = 0.005),
    )

    @Test
    fun logsManualMealWithComponentsAndProvenance() = runTest {
        val input = MealEntryInput(
            text = "  Oats & berries  ",
            eventTime = eventTime,
            components = listOf(oats, berries),
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        )

        val saved = service.log(input, traceId)

        assertEquals("id-1", saved.id)
        assertEquals(SourceId.MANUAL, saved.source)
        assertNull(saved.externalId)
        assertNull(saved.sourceRevision)
        assertEquals(emptyList(), saved.photoRefs)
        assertEquals(clock.epochMs, saved.updatedAtMs)
        assertEquals(eventTime, saved.eventTime)
        assertEquals("  Oats & berries  ", saved.meal.text)
        assertEquals(listOf(oats, berries), saved.meal.components)
        assertEquals(1.5, saved.meal.portionFactor)
        assertEquals(MealDuration.ABOUT_30, saved.meal.duration)
        assertNull(saved.meal.reportedCarbsGrams)
        assertNull(saved.meal.carbsSource)
        assertNull(saved.meal.analysis)
        assertEquals(1.0, saved.meal.components.first().unitCount)
        assertEquals(1.5 * (30.0 + 8.0), saved.meal.totalMacros.carbsGrams, 1e-9)
        assertEquals(311.25, requireNotNull(saved.meal.kcal), 1e-9)
        assertEquals(listOf(saved), repository.inserted)
        assertEquals(listOf(saved), repository.activeMeals)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun allowsEmptyDescription() = runTest {
        val saved = service.log(
            MealEntryInput(text = "", eventTime = eventTime, components = listOf(oats)),
            traceId,
        )

        assertEquals("", saved.meal.text)
        assertEquals(listOf(saved), repository.activeMeals)
    }

    @Test
    fun logsTitleOnlyMealWithoutComponents() = runTest {
        val saved = service.log(
            MealEntryInput(text = "Oats", eventTime = eventTime, components = emptyList()),
            traceId,
        )

        assertTrue(saved.meal.components.isEmpty())
        assertEquals(null, saved.meal.carbsGrams)
        assertEquals(listOf(saved), repository.activeMeals)
    }

    @Test
    fun rejectsMealWithoutComponentsAndWithBlankText() = runTest {
        val error = assertFailsWith<DomainError.Validation> {
            service.log(
                MealEntryInput(text = " ", eventTime = eventTime, components = emptyList()),
                traceId,
            )
        }

        assertEquals(DomainError.Field.MEAL_COMPONENTS, error.field)
        assertTrue(repository.inserted.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsNonFiniteOrNonPositivePortionFactor() = runTest {
        val invalid = listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)

        for (factor in invalid) {
            val error = assertFailsWith<DomainError.Validation> {
                service.log(
                    MealEntryInput(
                        text = "Oats",
                        eventTime = eventTime,
                        components = listOf(oats),
                        portionFactor = factor,
                    ),
                    traceId,
                )
            }
            assertEquals(DomainError.Field.PORTION_FACTOR, error.field)
        }
        assertTrue(repository.inserted.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsFutureEventTimeButAllowsNow() = runTest {
        val future = EventTime(utcEpochMs = clock.epochMs + 1, utcOffsetSeconds = 0)
        val error = assertFailsWith<DomainError.Validation> {
            service.log(
                MealEntryInput(text = "Oats", eventTime = future, components = listOf(oats)),
                traceId,
            )
        }

        assertEquals(DomainError.Field.EVENT_TIME, error.field)
        val now = EventTime(utcEpochMs = clock.epochMs, utcOffsetSeconds = 0)
        val saved = service.log(
            MealEntryInput(text = "Oats", eventTime = now, components = listOf(oats)),
            traceId,
        )
        assertEquals(now, saved.eventTime)
    }

    @Test
    fun editReplacesEditableFieldsAndKeepsIdentityAndProvenance() = runTest {
        val existing = existingManualMeal()
        repository.insertManual(existing)
        clock.epochMs += 30_000
        val newComponent = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        )
        val input = MealEntryInput(
            text = "Toast",
            eventTime = EventTime(utcEpochMs = eventTime.utcEpochMs - 60_000, utcOffsetSeconds = 3_600),
            components = listOf(newComponent),
            portionFactor = 2.0,
            duration = MealDuration.OVER_45,
            photos = listOfNotNull(PhotoRef.parse(PHOTO_FILE_REF)),
        )

        val updated = service.edit(existing.id, input, traceId)

        assertEquals(existing.id, updated.id)
        assertEquals(SourceId.MANUAL, updated.source)
        assertEquals(existing.externalId, updated.externalId)
        assertEquals(existing.sourceRevision, updated.sourceRevision)
        assertEquals(listOf(PHOTO_FILE_REF), updated.photoRefs)
        assertEquals(clock.epochMs, updated.updatedAtMs)
        assertEquals(input.eventTime, updated.eventTime)
        assertEquals("Toast", updated.meal.text)
        assertEquals(listOf(newComponent), updated.meal.components)
        assertEquals(2.0, updated.meal.portionFactor)
        assertEquals(MealDuration.OVER_45, updated.meal.duration)
        assertEquals(listOf(updated), repository.updated)
        assertEquals(updated, repository.findActiveById(existing.id))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editRejectsMissingOrSoftDeletedMealAsNotFound() = runTest {
        val missing = assertFailsWith<DomainError.NotFound> {
            service.edit("missing", input(text = "Toast"), traceId)
        }
        assertEquals("Record not found", missing.message)

        val existing = existingManualMeal()
        repository.insertManual(existing)
        repository.softDelete(existing.id, clock.epochMs)
        assertFailsWith<DomainError.NotFound> {
            service.edit(existing.id, input(text = "Toast"), traceId)
        }

        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editThrowsNotFoundWhenMealIsSoftDeletedBetweenFindAndUpdate() = runTest {
        val existing = existingManualMeal()
        repository.insertManual(existing)
        val racingRepository = object : MealRepository by repository {
            override suspend fun update(reading: MealReading): Boolean {
                repository.softDelete(reading.id, clock.epochMs)
                return repository.update(reading)
            }
        }
        val racingService = MealEntryService(racingRepository, clock, idGenerator, logger)

        val error = assertFailsWith<DomainError.NotFound> {
            racingService.edit(existing.id, input(text = "Toast"), traceId)
        }

        assertEquals("Record not found", error.message)
        assertNull(repository.findActiveById(existing.id))
        assertTrue(repository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editRejectsImportedMealWithoutChangingIt() = runTest {
        val imported = importedMeal()
        repository.insertManual(imported)

        val error = assertFailsWith<DomainError.Validation> {
            service.edit(imported.id, input(text = "Edited"), traceId)
        }

        assertEquals(DomainError.Field.MEAL_SOURCE, error.field)
        assertTrue(repository.updated.isEmpty())
        assertEquals(imported, repository.findActiveById(imported.id))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editValidatesComponentsFactorAndTime() = runTest {
        val existing = existingManualMeal()
        repository.insertManual(existing)

        val noComponents = assertFailsWith<DomainError.Validation> {
            service.edit(existing.id, input(text = " ").copy(components = emptyList()), traceId)
        }
        assertEquals(DomainError.Field.MEAL_COMPONENTS, noComponents.field)

        val badFactor = assertFailsWith<DomainError.Validation> {
            service.edit(existing.id, input(text = "Toast").copy(portionFactor = 0.0), traceId)
        }
        assertEquals(DomainError.Field.PORTION_FACTOR, badFactor.field)

        val future = assertFailsWith<DomainError.Validation> {
            service.edit(
                existing.id,
                input(text = "Toast").copy(
                    eventTime = EventTime(utcEpochMs = clock.epochMs + 1, utcOffsetSeconds = 0),
                ),
                traceId,
            )
        }
        assertEquals(DomainError.Field.EVENT_TIME, future.field)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun storageFailureOnLogAndEditLogsOnceWithoutHealthData() = runTest {
        val cause = IllegalStateException("SECRET-MEAL-TEXT 41 g could not be stored")
        repository.failure = cause

        val logError = assertFailsWith<DomainError.Storage> {
            service.log(input(text = "SECRET-MEAL-TEXT"), traceId)
        }

        assertSame(cause, logError.cause)
        val logRecord = logger.records.single()
        assertEquals(traceId, logRecord.traceId)
        assertEquals(Severity.ERROR, logRecord.severity)
        assertEquals("diary.meal_write_failed", logRecord.eventCode.value)
        assertEquals("java.lang.IllegalStateException", logRecord.error?.typeName)
        assertFalse(logRecord.toString().contains("SECRET-MEAL-TEXT"))
        assertFalse(logRecord.toString().contains("41 g"))
        assertFalse(logRecord.toString().contains("could not be stored"))

        logger.records.clear()
        repository.failure = null
        val existing = existingManualMeal()
        repository.insertManual(existing)
        repository.failure = IllegalStateException("SECRET-FIND 38 g could not be read")
        assertFailsWith<DomainError.Storage> {
            service.edit(existing.id, input(text = "SECRET-FIND"), traceId)
        }
        val findRecord = logger.records.single()
        assertEquals(traceId, findRecord.traceId)
        assertEquals("diary.meal_write_failed", findRecord.eventCode.value)
        assertFalse(findRecord.toString().contains("SECRET-FIND"))

        logger.records.clear()
        repository.failure = null
        repository.updateFailure = IllegalStateException("SECRET-EDIT 38 g could not be updated")
        val editError = assertFailsWith<DomainError.Storage> {
            service.edit(existing.id, input(text = "SECRET-EDIT"), traceId)
        }

        assertSame(repository.updateFailure, editError.cause)
        val editRecord = logger.records.single()
        assertEquals(traceId, editRecord.traceId)
        assertEquals("diary.meal_write_failed", editRecord.eventCode.value)
        assertFalse(editRecord.toString().contains("SECRET-EDIT"))
    }

    @Test
    fun unexpectedFailureLogsOnceAndSurfacesAsStorage() = runTest {
        val cause = IllegalArgumentException("unexpected meal failure")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.log(input(text = "Oats"), traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals("diary.meal_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalArgumentException", record.error?.typeName)

        logger.records.clear()
        repository.failure = null
        val existing = existingManualMeal()
        repository.insertManual(existing)
        repository.updateFailure = IllegalArgumentException("unexpected edit failure")
        val editError = assertFailsWith<DomainError.Storage> {
            service.edit(existing.id, input(text = "Toast"), traceId)
        }
        assertSame(repository.updateFailure, editError.cause)
        assertEquals("diary.meal_write_failed", logger.records.single().eventCode.value)
        assertEquals(traceId, logger.records.single().traceId)
    }

    @Test
    fun rethrowsCancellationAndFatalErrorWithoutLogging() = runTest {
        repository.failure = CancellationException("collector cancelled")
        assertFailsWith<CancellationException> {
            service.log(input(text = "Oats"), traceId)
        }

        repository.failure = null
        val existing = existingManualMeal()
        repository.insertManual(existing)
        repository.updateFailure = CancellationException("cancelled during edit")
        assertFailsWith<CancellationException> {
            service.edit(existing.id, input(text = "Toast"), traceId)
        }

        repository.failure = AssertionError("fatal")
        assertFailsWith<AssertionError> {
            service.log(input(text = "Oats"), traceId)
        }

        assertTrue(logger.records.isEmpty())
    }

    private fun input(text: String): MealEntryInput = MealEntryInput(
        text = text,
        eventTime = eventTime,
        components = listOf(oats),
        portionFactor = 1.0,
        duration = null,
    )

    private fun existingManualMeal(): MealReading = MealReading(
        id = "meal-1",
        meal = MealRecord(
            text = "Oats",
            components = listOf(oats),
            source = SourceId.MANUAL,
        ),
        eventTime = eventTime,
        externalId = "ext-local",
        updatedAtMs = 1_699_999_001_000L,
        sourceRevision = 4,
        photoRefs = listOf(PHOTO_FILE_REF),
    )

    private fun importedMeal(): MealReading = MealReading(
        id = "meal-imported-1",
        meal = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = eventTime,
        externalId = "ext-meal-1",
        updatedAtMs = 1_699_999_001_000L,
        sourceRevision = 2,
    )
}

private const val PHOTO_FILE_REF = "00000000-0000-4000-8000-000000000001.jpg"
