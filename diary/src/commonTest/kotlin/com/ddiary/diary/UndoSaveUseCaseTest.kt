package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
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

class UndoSaveUseCaseTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val deleteRecord = DeleteRecordUseCase(glucoseRepository, insulinRepository, mealRepository, clock, logger)
    private val useCase = UndoSaveUseCase(
        deleteRecord,
        glucoseRepository,
        insulinRepository,
        mealRepository,
        clock,
        logger,
    )
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7200)
    private val reading = GlucoseReading(
        id = "glucose-1",
        value = GlucoseValue.fromMgDl(126.0),
        status = GlucosePlausibilityStatus.LO,
        eventTime = eventTime,
        source = SourceId.XDRIP,
        externalId = "ext-glucose-1",
        updatedAtMs = 1_699_999_001_000L,
    )
    private val dose = InsulinRecord(
        id = "insulin-1",
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = eventTime,
        injectionSite = InjectionSite.ABDOMEN,
        injectionSide = InjectionSide.LEFT,
        isAirShot = false,
        source = SourceId.NFC_PEN,
        externalId = "ext-insulin-1",
        updatedAtMs = 1_699_999_001_000L,
    )
    private val meal = MealReading(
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
        eventTime = eventTime,
        externalId = null,
        updatedAtMs = 1_699_999_001_000L,
    )

    @Test
    fun undoOfANewRecordSoftDeletesItWithTheClockTimestamp() = runTest {
        glucoseRepository.emit(listOf(reading))
        insulinRepository.existing += dose

        assertEquals(
            RecordActionResult.Done,
            useCase.undoNew(RecordType.GLUCOSE, reading.id, traceId),
        )
        assertEquals(
            RecordActionResult.Done,
            useCase.undoNew(RecordType.INSULIN, dose.id, traceId),
        )

        assertEquals(listOf(reading.id to clock.epochMs), glucoseRepository.softDeleteCalls)
        assertEquals(listOf(dose.id to clock.epochMs), insulinRepository.softDeleteCalls)
        assertTrue(glucoseRepository.findActiveById(reading.id) == null)
        assertTrue(insulinRepository.findActiveById(dose.id) == null)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoOfAGlucoseEditWritesBackThePreviousEditableValuesWithClockTimestamp() = runTest {
        glucoseRepository.emit(listOf(reading))
        val service = GlucoseEntryService(
            glucoseRepository,
            clock,
            SequentialIdGenerator(),
            logger,
        )
        val edited = service.edit(
            reading.id,
            GlucoseEdit(
                mgDl = 180.0,
                eventTime = EventTime(utcEpochMs = eventTime.utcEpochMs - 60_000, utcOffsetSeconds = 3600),
            ),
            traceId,
        )
        assertEquals(180.0, edited.value.mgDl)
        clock.epochMs += 60_000
        val undoAtMs = clock.epochMs

        val result = useCase.undoEdit(reading, traceId)

        val expected = reading.copy(updatedAtMs = undoAtMs)
        assertEquals(RecordActionResult.Done, result)
        assertEquals(expected, glucoseRepository.updated.last())
        assertEquals(expected, glucoseRepository.findActiveById(reading.id))
        assertTrue(expected.updatedAtMs > edited.updatedAtMs)
        assertEquals(reading.id, glucoseRepository.findActiveById(reading.id)?.id)
        assertEquals(GlucosePlausibilityStatus.LO, glucoseRepository.findActiveById(reading.id)?.status)
        assertEquals(SourceId.XDRIP, glucoseRepository.findActiveById(reading.id)?.source)
        assertEquals("ext-glucose-1", glucoseRepository.findActiveById(reading.id)?.externalId)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoOfAnInsulinEditWritesBackThePreviousEditableValuesWithClockTimestamp() = runTest {
        insulinRepository.existing += dose
        val service = InsulinTestHarness(repository = insulinRepository).service
        val edited = service.edit(
            dose.id,
            InsulinEdit(
                insulinId = "humalog",
                doseUnits = 6.5,
                eventTime = eventTime,
                injectionSite = InjectionSite.THIGH,
                injectionSide = InjectionSide.RIGHT,
                isAirShot = true,
            ),
            traceId,
        )
        assertEquals(6.5, edited.dose.units)
        assertEquals(true, edited.isAirShot)
        clock.epochMs += 60_000
        val undoAtMs = clock.epochMs

        val result = useCase.undoEdit(dose, traceId)

        val expected = dose.copy(updatedAtMs = undoAtMs)
        assertEquals(RecordActionResult.Done, result)
        assertEquals(expected, insulinRepository.updated.last())
        assertEquals(expected, insulinRepository.findActiveById(dose.id))
        assertTrue(expected.updatedAtMs > edited.updatedAtMs)
        assertEquals(dose.id, insulinRepository.findActiveById(dose.id)?.id)
        assertEquals(SourceId.NFC_PEN, insulinRepository.findActiveById(dose.id)?.source)
        assertEquals("ext-insulin-1", insulinRepository.findActiveById(dose.id)?.externalId)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoOfAMealEditWritesBackThePreviousValuesWithClockTimestamp() = runTest {
        mealRepository.insertManual(meal)
        val service = MealEntryService(mealRepository, clock, SequentialIdGenerator(), logger)
        val edited = service.edit(
            meal.id,
            MealEntryInput(
                text = "Porridge with berries",
                eventTime = EventTime(utcEpochMs = eventTime.utcEpochMs - 60_000, utcOffsetSeconds = 3600),
                components = meal.meal.components,
                portionFactor = 1.5,
            ),
            traceId,
        )
        assertEquals("Porridge with berries", edited.meal.text)
        clock.epochMs += 60_000
        val undoAtMs = clock.epochMs

        val result = useCase.undoEdit(meal, traceId)

        val expected = meal.copy(updatedAtMs = undoAtMs)
        assertEquals(RecordActionResult.Done, result)
        assertEquals(expected, mealRepository.updated.last())
        assertEquals(expected, mealRepository.findActiveById(meal.id))
        assertTrue(expected.updatedAtMs > edited.updatedAtMs)
        assertEquals(SourceId.MANUAL, mealRepository.findActiveById(meal.id)?.source)
        assertEquals(null, mealRepository.findActiveById(meal.id)?.externalId)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoOfAnEditReturnsNotFoundWhenTheRecordIsMissingOrDeleted() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.softDelete(reading.id, clock.epochMs)
        insulinRepository.existing += dose
        insulinRepository.softDelete(dose.id, clock.epochMs)

        assertEquals(RecordActionResult.NotFound, useCase.undoEdit(reading, traceId))
        assertEquals(RecordActionResult.NotFound, useCase.undoEdit(dose, traceId))
        assertEquals(RecordActionResult.NotFound, useCase.undoEdit(meal, traceId))
        mealRepository.insertManual(meal)
        mealRepository.softDelete(meal.id, clock.epochMs)
        assertEquals(RecordActionResult.NotFound, useCase.undoEdit(meal, traceId))

        assertTrue(mealRepository.updated.isEmpty())
        assertTrue(glucoseRepository.updated.isEmpty())
        assertTrue(insulinRepository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoEditStorageFailureLogsOnceWithFixedCodeAndTraceIdWithoutHealthData() = runTest {
        glucoseRepository.emit(listOf(reading))
        val cause = IllegalStateException("row 126.5 could not be updated")
        glucoseRepository.failure = cause

        val error = assertFailsWith<DomainError.Storage> { useCase.undoEdit(reading, traceId) }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.record_undo_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("126.5"), rendered)
        assertFalse(rendered.contains("could not be updated"), rendered)

        logger.records.clear()
        insulinRepository.existing += dose
        insulinRepository.failure = IllegalStateException("row 4.5 could not be updated")
        assertFailsWith<DomainError.Storage> { useCase.undoEdit(dose, traceId) }
        assertEquals("diary.record_undo_failed", logger.records.single().eventCode.value)
        assertEquals(traceId, logger.records.single().traceId)

        logger.records.clear()
        mealRepository.insertManual(meal)
        mealRepository.failure = IllegalStateException("meal Porridge could not be updated")
        assertFailsWith<DomainError.Storage> { useCase.undoEdit(meal, traceId) }
        val mealRecord = logger.records.single()
        assertEquals("diary.record_undo_failed", mealRecord.eventCode.value)
        assertEquals(traceId, mealRecord.traceId)
        assertFalse(mealRecord.toString().contains("Porridge"), mealRecord.toString())
    }

    @Test
    fun undoEditRethrowsCancellationAndFatalErrorWithoutLogging() = runTest {
        glucoseRepository.emit(listOf(reading))
        glucoseRepository.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { useCase.undoEdit(reading, traceId) }

        insulinRepository.existing += dose
        insulinRepository.failure = AssertionError("fatal")
        assertFailsWith<AssertionError> { useCase.undoEdit(dose, traceId) }

        assertTrue(logger.records.isEmpty())

        mealRepository.insertManual(meal)
        mealRepository.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { useCase.undoEdit(meal, traceId) }
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun undoOfAMealEditReturnsNotFoundWhenTheUpdateWritesNoRow() = runTest {
        mealRepository.insertManual(meal)
        val rejecting = UndoSaveUseCase(
            deleteRecord,
            glucoseRepository,
            insulinRepository,
            UpdateRejectingMealRepository(mealRepository),
            clock,
            logger,
        )

        assertEquals(RecordActionResult.NotFound, rejecting.undoEdit(meal, traceId))

        assertTrue(mealRepository.updated.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    private class UpdateRejectingMealRepository(private val delegate: MealRepository) :
        MealRepository by delegate {
        override suspend fun update(reading: MealReading): Boolean = false
    }
}
