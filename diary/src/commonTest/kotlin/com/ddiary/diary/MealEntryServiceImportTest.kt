package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MealSourceEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class MealEntryServiceImportTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val repository = FakeMealRepository()
    private val service = MealEntryService(repository, clock, idGenerator, logger)
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7_200)

    @Test
    fun importsActiveMealWithProvenanceReportedMacrosAndOpaqueAnalysis() = runTest {
        val event = active(
            externalId = "ext-1",
            revision = 3,
            text = "  beet soup\nwith dill  ",
            reportedCarbsGrams = 41.0,
        ).withExtras(
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
            carbsSource = CarbsSource.ANCHOR,
            analysis = "Beet soup\nNAME: Beet soup",
        )

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(MealImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 0), result)
        val write = repository.importBatches.single().single() as MealImportWrite.Active
        val reading = write.reading
        assertEquals("id-1", reading.id)
        assertEquals(eventTime, reading.eventTime)
        assertEquals(SourceId.LOCAL_COMPANION, reading.source)
        assertEquals("ext-1", reading.externalId)
        assertEquals(3, reading.sourceRevision)
        assertEquals(clock.epochMs, reading.updatedAtMs)
        assertEquals(1.0, reading.meal.portionFactor)
        assertNull(reading.meal.duration)
        assertEquals(emptyList(), reading.photoRefs)
        assertEquals("  beet soup\nwith dill  ", reading.meal.text)
        assertTrue(reading.meal.components.isEmpty())
        assertEquals(41.0, reading.meal.reportedCarbsGrams)
        assertEquals(12.5, reading.meal.reportedProteinGrams)
        assertEquals(3.0, reading.meal.reportedFatGrams)
        assertEquals(CarbsSource.ANCHOR, reading.meal.carbsSource)
        assertEquals("Beet soup\nNAME: Beet soup", reading.meal.analysis)
        assertEquals(41.0, reading.meal.carbsGrams)
        assertEquals(241.0, requireNotNull(reading.meal.kcal), 1e-9)
        assertEquals(listOf(reading), repository.activeMeals)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun keepsAbsentAndEmptyAnalysisApartAndNeverFabricatesZeroCarbs() = runTest {
        val result = service.importBatch(
            listOf(
                active(externalId = "absent", text = "beet soup"),
                active(externalId = "empty", text = "beet soup").withExtras(analysis = ""),
            ),
            traceId,
        )

        assertEquals(MealImportResult(written = 2, ignored = 0, skippedInvalid = 0), result)
        val byExternalId = repository.activeMeals.associateBy { it.externalId }
        assertNull(byExternalId.getValue("absent").meal.analysis)
        assertNull(byExternalId.getValue("absent").meal.reportedCarbsGrams)
        assertNull(byExternalId.getValue("absent").meal.carbsGrams)
        assertNull(byExternalId.getValue("absent").meal.kcal)
        assertEquals("", byExternalId.getValue("empty").meal.analysis)
        assertNull(byExternalId.getValue("empty").meal.reportedCarbsGrams)
        assertNull(byExternalId.getValue("empty").meal.carbsGrams)
        assertNull(byExternalId.getValue("empty").meal.kcal)
    }

    @Test
    fun storesReportedGramsWithoutDisplayRounding() = runTest {
        val rawCarbs = 41.123456789
        val rawProtein = 12.987654321
        val rawFat = 3.456789123

        service.importBatch(
            listOf(
                active(externalId = "ext-1", reportedCarbsGrams = rawCarbs).withExtras(
                    reportedProteinGrams = rawProtein,
                    reportedFatGrams = rawFat,
                ),
            ),
            traceId,
        )

        val meal = repository.activeMeals.single().meal
        assertEquals(rawCarbs, meal.reportedCarbsGrams)
        assertEquals(rawProtein, meal.reportedProteinGrams)
        assertEquals(rawFat, meal.reportedFatGrams)
    }

    @Test
    fun activeEventMoreThanSixtySecondsAheadIsSkippedAndCounted() = runTest {
        val allowed = active(externalId = "allowed").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_000, utcOffsetSeconds = 0),
        )
        val future = active(externalId = "future").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_001, utcOffsetSeconds = 0),
        )

        val result = service.importBatch(listOf(future, allowed), traceId)

        assertEquals(MealImportResult(written = 1, ignored = 0, skippedInvalid = 0, skippedFuture = 1), result)
        assertEquals(listOf("allowed"), repository.activeMeals.map { it.externalId })
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun invalidMealEventsAreSkippedAndCountedWithoutFailingTheBatch() = runTest {
        val invalid = listOf(
            active(externalId = "negative-carbs", reportedCarbsGrams = -1.0),
            active(externalId = "nan-carbs", reportedCarbsGrams = Double.NaN),
            active(externalId = "inf-carbs", reportedCarbsGrams = Double.POSITIVE_INFINITY),
            active(externalId = "negative-protein").withExtras(reportedProteinGrams = -1.0),
            active(externalId = "nan-fat").withExtras(reportedFatGrams = Double.NaN),
            active(externalId = "source-without-carbs").withExtras(carbsSource = CarbsSource.MANUAL),
            active(externalId = "manual-zero-components").withExtras(source = SourceId.MANUAL),
        )
        val valid = active(externalId = "valid")

        val result = service.importBatch(invalid + valid, traceId)

        assertEquals(
            MealImportResult(written = 1, ignored = 0, skippedInvalid = invalid.size, skippedFuture = 0),
            result,
        )
        assertEquals(listOf("valid"), repository.activeMeals.map { it.externalId })
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun allInvalidOrEmptyBatchReturnsCountsWithoutTouchingTheRepository() = runTest {
        assertEquals(
            MealImportResult(written = 0, ignored = 0, skippedInvalid = 0, skippedFuture = 0),
            service.importBatch(emptyList(), traceId),
        )
        assertEquals(
            MealImportResult(written = 0, ignored = 0, skippedInvalid = 1, skippedFuture = 0),
            service.importBatch(listOf(active(externalId = "bad", reportedCarbsGrams = -1.0)), traceId),
        )
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun deletedEventMapsToSourceDeletionWithClockTimestamps() = runTest {
        service.importBatch(listOf(active(externalId = "ext-1", revision = 1)), traceId)
        val id = repository.activeMeals.single().id
        assertEquals("id-1", id)
        val event = MealSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "ext-1",
            sourceRevision = 4,
            eventTime = eventTime,
        )

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(MealImportResult(written = 1, ignored = 0, skippedInvalid = 0), result)
        assertEquals(
            MealImportWrite.Deleted(
                source = SourceId.LOCAL_COMPANION,
                externalId = "ext-1",
                sourceRevision = 4,
                updatedAtMs = clock.epochMs,
                deletedAtMs = clock.epochMs,
            ),
            repository.importBatches.last().single(),
        )
        assertTrue(repository.activeMeals.isEmpty())
        assertTrue(repository.observeMealsBetween(0, Long.MAX_VALUE).first().isEmpty())
    }

    @Test
    fun mixedBatchCountsWrittenIgnoredAndSkipped() = runTest {
        service.importBatch(listOf(active(externalId = "ext-1", revision = 1)), traceId)
        clock.epochMs += 1_000
        val result = service.importBatch(
            listOf(
                active(externalId = "ext-1", revision = 1, text = "stale"),
                active(externalId = "bad", reportedCarbsGrams = -1.0),
                active(externalId = "future").copy(
                    eventTime = EventTime(utcEpochMs = clock.epochMs + 60_001, utcOffsetSeconds = 0),
                ),
                active(externalId = "ext-2", revision = 1, text = "fresh"),
            ),
            traceId,
        )

        assertEquals(
            MealImportResult(written = 1, ignored = 1, skippedInvalid = 1, skippedFuture = 1),
            result,
        )
        assertEquals(setOf("ext-1", "ext-2"), repository.activeMeals.map { it.externalId }.toSet())
    }

    @Test
    fun userDeletedMealIsIgnoredByImportsAndRangeReadHidesDeletedMeals() = runTest {
        service.importBatch(listOf(active(externalId = "ext-1", revision = 1)), traceId)
        val id = repository.activeMeals.single().id
        repository.markDeletedByUser(id)

        val activeResult = service.importBatch(
            listOf(active(externalId = "ext-1", revision = 5, text = "restored?")),
            traceId,
        )
        val deleteResult = service.importBatch(
            listOf(
                MealSourceEvent.Deleted(
                    source = SourceId.LOCAL_COMPANION,
                    externalId = "ext-1",
                    sourceRevision = 6,
                    eventTime = eventTime,
                ),
            ),
            traceId,
        )

        assertEquals(MealImportResult(written = 0, ignored = 1, skippedInvalid = 0), activeResult)
        assertEquals(MealImportResult(written = 0, ignored = 1, skippedInvalid = 0), deleteResult)
        assertTrue(repository.activeMeals.isEmpty())
        assertTrue(repository.observeMealsBetween(0, Long.MAX_VALUE).first().isEmpty())
    }

    @Test
    fun fakeRangeReadIsHalfOpenOrderedAndHidesSourceDeletedRows() = runTest {
        service.importBatch(
            listOf(
                active(externalId = "before", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 999, utcOffsetSeconds = 0),
                ),
                active(externalId = "from", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 1_000, utcOffsetSeconds = 0),
                ),
                active(externalId = "a", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 1_500, utcOffsetSeconds = 0),
                ),
                active(externalId = "b", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 1_500, utcOffsetSeconds = 0),
                ),
                active(externalId = "to", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 2_000, utcOffsetSeconds = 0),
                ),
                active(externalId = "deleted", revision = 1).copy(
                    eventTime = EventTime(utcEpochMs = 1_250, utcOffsetSeconds = 0),
                ),
            ),
            traceId,
        )
        service.importBatch(
            listOf(
                MealSourceEvent.Deleted(
                    source = SourceId.LOCAL_COMPANION,
                    externalId = "deleted",
                    sourceRevision = 2,
                    eventTime = eventTime,
                ),
            ),
            traceId,
        )

        val rows = repository.observeMealsBetween(1_000, 2_000).first()

        assertEquals(listOf("from", "a", "b"), rows.map { it.externalId })
    }

    @Test
    fun storageFailureLogsOnceWithoutHealthDataAndSurfacesAsStorage() = runTest {
        val cause = IllegalStateException("could not store SECRET-MEAL-TEXT 41 g")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.importBatch(listOf(active(externalId = "ext-1", reportedCarbsGrams = 41.0)), traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.meal_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertFalse(record.toString().contains("SECRET-MEAL-TEXT"))
        assertFalse(record.toString().contains("41 g"))
        assertFalse(record.toString().contains("could not store"))
    }

    @Test
    fun unexpectedFailureLogsOnceAndSurfacesAsStorage() = runTest {
        val cause = IllegalArgumentException("unexpected failure")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.importBatch(listOf(active(externalId = "ext-1")), traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals("diary.meal_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalArgumentException", record.error?.typeName)
    }

    @Test
    fun rethrowsCancellationWithoutLoggingOrWrapping() = runTest {
        repository.failure = CancellationException("collector cancelled")

        assertFailsWith<CancellationException> {
            service.importBatch(listOf(active(externalId = "ext-1")), traceId)
        }

        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rethrowsFatalErrorWithoutLoggingOrWrapping() = runTest {
        repository.failure = AssertionError("fatal")

        assertFailsWith<AssertionError> {
            service.importBatch(listOf(active(externalId = "ext-1")), traceId)
        }

        assertTrue(logger.records.isEmpty())
    }

    private fun active(
        externalId: String,
        revision: Long? = 1,
        text: String = "beet soup",
        reportedCarbsGrams: Double? = null,
    ): MealSourceEvent.Active = MealSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = revision,
        eventTime = eventTime,
        text = text,
        reportedCarbsGrams = reportedCarbsGrams,
    )

    private fun MealSourceEvent.Active.withExtras(
        reportedProteinGrams: Double? = this.reportedProteinGrams,
        reportedFatGrams: Double? = this.reportedFatGrams,
        carbsSource: CarbsSource? = this.carbsSource,
        analysis: String? = this.analysis,
        source: SourceId = this.source,
    ): MealSourceEvent.Active = copy(
        reportedProteinGrams = reportedProteinGrams,
        reportedFatGrams = reportedFatGrams,
        carbsSource = carbsSource,
        analysis = analysis,
        source = source,
    )
}
