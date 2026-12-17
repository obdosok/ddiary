package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class RestoreRecordUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val useCase = RestoreRecordUseCase(glucoseRepository, insulinRepository, mealRepository, clock, logger)
    private val traceId = TraceId("trace-1")
    private val reading = GlucoseReading(
        id = "glucose-1",
        value = GlucoseValue.fromMgDl(126.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        source = SourceId.NFC_PEN,
        externalId = "ext-glucose-1",
        updatedAtMs = 1_699_999_001_000L,
    )
    private val dose = InsulinRecord(
        id = "insulin-1",
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.LOCAL_COMPANION,
        externalId = "ext-insulin-1",
        updatedAtMs = 1_699_999_001_000L,
    )
    private val manualMeal = MealReading(
        id = "meal-1",
        meal = MealRecord(
            text = "Porridge",
            components = listOf(
                MealComponent(
                    name = "Oats",
                    naturalUnit = NaturalUnit.PIECE,
                    unitCount = 1.0,
                    macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
                ),
            ),
            source = SourceId.MANUAL,
        ),
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        externalId = null,
        updatedAtMs = 1_699_999_001_000L,
    )
    private val importedMeal = MealReading(
        id = "meal-imported-1",
        meal = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200),
        externalId = "ext-meal-1",
        updatedAtMs = 1_699_999_001_000L,
        sourceRevision = 2,
    )

    @Test
    fun restoresDeletedGlucoseInsulinAndMealRecordsFromAnySource() = runTest {
        glucoseRepository.emit(listOf(reading))
        insulinRepository.existing += dose
        mealRepository.emitMeals(listOf(manualMeal, importedMeal))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        insulinRepository.softDelete(dose.id, clock.epochMs)
        mealRepository.softDelete(manualMeal.id, clock.epochMs)
        mealRepository.softDelete(importedMeal.id, clock.epochMs)

        assertEquals(RecordActionResult.Done, useCase(RecordType.GLUCOSE, reading.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.INSULIN, dose.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.MEAL, manualMeal.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.MEAL, importedMeal.id, traceId))

        assertEquals(reading, glucoseRepository.findActiveById(reading.id))
        assertEquals(dose, insulinRepository.findActiveById(dose.id))
        assertEquals(manualMeal, mealRepository.findActiveById(manualMeal.id))
        assertEquals(importedMeal, mealRepository.findActiveById(importedMeal.id))
        assertEquals(listOf(reading.id), glucoseRepository.restoreCalls)
        assertEquals(listOf(dose.id), insulinRepository.restoreCalls)
        assertEquals(listOf(manualMeal.id, importedMeal.id), mealRepository.restoreCalls)
        assertTrue(mealRepository.userDeletedIds.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun restoringAnActiveRecordIsANoOp() = runTest {
        glucoseRepository.emit(listOf(reading))
        insulinRepository.existing += dose
        mealRepository.emitMeals(listOf(manualMeal, importedMeal))

        assertEquals(RecordActionResult.Done, useCase(RecordType.GLUCOSE, reading.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.INSULIN, dose.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.MEAL, manualMeal.id, traceId))
        assertEquals(RecordActionResult.Done, useCase(RecordType.MEAL, importedMeal.id, traceId))

        assertTrue(glucoseRepository.restoreCalls.isEmpty())
        assertTrue(insulinRepository.restoreCalls.isEmpty())
        assertTrue(mealRepository.restoreCalls.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun returnsNotFoundForMissingRecords() = runTest {
        assertEquals(RecordActionResult.NotFound, useCase(RecordType.GLUCOSE, "missing", traceId))
        assertEquals(RecordActionResult.NotFound, useCase(RecordType.INSULIN, "missing", traceId))
        assertEquals(RecordActionResult.NotFound, useCase(RecordType.MEAL, "missing", traceId))

        assertTrue(glucoseRepository.deletedIds.isEmpty())
        assertTrue(insulinRepository.deletedIds.isEmpty())
        assertTrue(mealRepository.userDeletedIds.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun storageFailureLogsOnceWithFixedCodeAndTraceIdWithoutHealthData() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        val cause = IllegalStateException("row 126.5 could not be restored")
        glucoseRepository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            useCase(RecordType.GLUCOSE, reading.id, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.record_restore_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("126.5"), rendered)
        assertFalse(rendered.contains("could not be restored"), rendered)

        logger.records.clear()
        insulinRepository.existing += dose
        insulinRepository.softDelete(dose.id, clock.epochMs)
        insulinRepository.failure = IllegalStateException("row 4.5 could not be restored")
        assertFailsWith<DomainError.Storage> { useCase(RecordType.INSULIN, dose.id, traceId) }
        assertEquals("diary.record_restore_failed", logger.records.single().eventCode.value)
        assertEquals(traceId, logger.records.single().traceId)

        logger.records.clear()
        mealRepository.emitMeals(listOf(manualMeal))
        mealRepository.softDelete(manualMeal.id, clock.epochMs)
        mealRepository.failure = IllegalStateException("SECRET-MEAL-TEXT could not be restored")
        assertFailsWith<DomainError.Storage> { useCase(RecordType.MEAL, manualMeal.id, traceId) }
        val mealRecord = logger.records.single()
        assertEquals("diary.record_restore_failed", mealRecord.eventCode.value)
        assertEquals(traceId, mealRecord.traceId)
        assertFalse(mealRecord.toString().contains("SECRET-MEAL-TEXT"))
    }

    @Test
    fun rethrowsCancellationAndFatalErrorWithoutLogging() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        glucoseRepository.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { useCase(RecordType.GLUCOSE, reading.id, traceId) }

        insulinRepository.existing += dose
        insulinRepository.softDelete(dose.id, clock.epochMs)
        insulinRepository.failure = AssertionError("fatal")
        assertFailsWith<AssertionError> { useCase(RecordType.INSULIN, dose.id, traceId) }

        mealRepository.emitMeals(listOf(manualMeal))
        mealRepository.softDelete(manualMeal.id, clock.epochMs)
        mealRepository.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { useCase(RecordType.MEAL, manualMeal.id, traceId) }

        assertTrue(logger.records.isEmpty())
    }
}
