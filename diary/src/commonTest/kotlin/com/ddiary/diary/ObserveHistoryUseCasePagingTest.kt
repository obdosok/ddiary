package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveHistoryUseCasePagingTest {
    private val clock = FakeClock(epochMs = NOW)
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val meal = FakeMealRepository()
    private val useCase = ObserveHistoryUseCase(glucose, insulin, meal, FakeActivityRepository(), clock)

    @Test
    fun firstPageIsTheLastSevenDaysFromClock() = runTest {
        glucose.emit(
            listOf(
                reading("start-edge", NOW - WEEK_MS),
                reading("too-old", NOW - WEEK_MS - 1),
                reading("now", NOW),
            ),
        )
        insulin.emitDoses(listOf(dose("old-dose", NOW - WEEK_MS - 1)))

        val feed = useCase.observe().first()

        assertEquals(listOf("now", "start-edge"), feed.recordIds())
        assertTrue(feed.hasMore)
    }

    @Test
    fun noOlderRecordsMeansNoMorePages() = runTest {
        glucose.emit(listOf(reading("recent", NOW - HOUR_MS)))

        val feed = useCase.observe().first()

        assertEquals(listOf("recent"), feed.recordIds())
        assertFalse(feed.hasMore)
    }

    @Test
    fun loadEarlierAddsThePreviousSevenDaysUntilNothingIsOlder() = runTest {
        glucose.emit(
            listOf(
                reading("page1", NOW - DAY_MS),
                reading("page2", NOW - 8 * DAY_MS),
                reading("page3", NOW - 15 * DAY_MS),
            ),
        )
        val pages = MutableStateFlow(1)
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe(pages).collect { feed -> emissions += feed }
        }

        assertEquals(1, emissions.size)
        assertEquals(listOf("page1"), emissions[0].recordIds())
        assertTrue(emissions[0].hasMore)

        pages.value = 2
        assertEquals(listOf("page1", "page2"), emissions[1].recordIds())
        assertTrue(emissions[1].hasMore)

        pages.value = 3
        assertEquals(listOf("page1", "page2", "page3"), emissions[2].recordIds())
        assertFalse(emissions[2].hasMore)
        job.cancel()
    }

    @Test
    fun olderMealsCreateMorePages() = runTest {
        meal.emitMeals(
            listOf(
                mealReading("meal-page1", NOW - DAY_MS),
                mealReading("meal-page2", NOW - 8 * DAY_MS),
            ),
        )
        val pages = MutableStateFlow(1)
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe(pages).collect { feed -> emissions += feed }
        }

        assertEquals(listOf("meal-page1"), emissions[0].recordIds())
        assertTrue(emissions[0].hasMore)

        pages.value = 2
        assertEquals(listOf("meal-page1", "meal-page2"), emissions[1].recordIds())
        assertFalse(emissions[1].hasMore)
        job.cancel()
    }

    @Test
    fun nonManualOlderReadingsDoNotCreateMorePages() = runTest {
        glucose.emit(
            listOf(
                reading("cgm-old", NOW - 8 * DAY_MS, source = SourceId.CGM_DIRECT),
                reading("manual", NOW - HOUR_MS),
            ),
        )

        val feed = useCase.observe().first()

        assertEquals(listOf("manual"), feed.recordIds())
        assertFalse(feed.hasMore)
    }

    @Test
    fun recordsSavedAtALaterTimeAfterObservationStartAppearOnTheFirstPage() = runTest {
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe().collect { feed -> emissions += feed }
        }

        clock.epochMs = NOW + HOUR_MS
        glucose.save(reading("saved-glucose", NOW + 10 * MINUTE_MS))
        insulin.save(dose("saved-dose", NOW + 20 * MINUTE_MS))

        assertEquals(listOf("saved-dose", "saved-glucose"), emissions.last().recordIds())
        job.cancel()
    }

    @Test
    fun reanchorsTheFirstPageToClockEachTimeItIsObservedAgain() = runTest {
        glucose.emit(listOf(reading("old", NOW - HOUR_MS)))
        val history = useCase.observe()
        assertEquals(listOf("old"), history.first().recordIds())

        clock.epochMs = NOW + 8 * DAY_MS

        val feed = history.first()
        assertTrue(feed.recordIds().isEmpty())
        assertTrue(feed.hasMore)
    }

    @Test
    fun observationsAreReactive() = runTest {
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe().collect { feed -> emissions += feed }
        }

        glucose.emit(listOf(reading("new", NOW - HOUR_MS)))

        assertTrue(emissions.size >= 2)
        assertEquals(listOf("new"), emissions.last().recordIds())
        job.cancel()
    }

    @Test
    fun aDeletedRecordLeavesTheHistoryFeedAndARestoredOneReturns() = runTest {
        glucose.save(reading("glucose", NOW - HOUR_MS))
        insulin.save(dose("insulin", NOW - 2 * HOUR_MS))
        val logger = FakeLogger()
        val deleteRecord = DeleteRecordUseCase(glucose, insulin, meal, clock, logger)
        val restoreRecord = RestoreRecordUseCase(glucose, insulin, meal, clock, logger)
        val traceId = TraceId("trace-1")
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe().collect { feed -> emissions += feed }
        }
        assertEquals(listOf("glucose", "insulin"), emissions.last().recordIds())

        assertEquals(RecordActionResult.Done, deleteRecord(RecordType.GLUCOSE, "glucose", traceId))
        assertEquals(listOf("insulin"), emissions.last().recordIds())

        assertEquals(RecordActionResult.Done, deleteRecord(RecordType.INSULIN, "insulin", traceId))
        assertTrue(emissions.last().recordIds().isEmpty())

        assertEquals(RecordActionResult.Done, restoreRecord(RecordType.GLUCOSE, "glucose", traceId))
        assertEquals(listOf("glucose"), emissions.last().recordIds())

        assertEquals(RecordActionResult.Done, restoreRecord(RecordType.INSULIN, "insulin", traceId))
        assertEquals(listOf("glucose", "insulin"), emissions.last().recordIds())
        assertTrue(logger.records.isEmpty())
        job.cancel()
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        source: SourceId = SourceId.MANUAL,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, 0),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun dose(id: String, utcEpochMs: Long): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun mealReading(id: String, utcEpochMs: Long): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs, 0),
        externalId = "ext-$id",
        updatedAtMs = utcEpochMs,
        sourceRevision = 1L,
    )

    private companion object {
        const val MINUTE_MS = 60 * 1_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
        const val WEEK_MS = 7 * DAY_MS
        const val NOW = 1_800_000_000_000L
    }
}

internal fun HistoryFeed.recordIds(): List<String> = days.flatMap { day ->
    day.records.map { record ->
        when (record) {
            is HistoryRecord.Glucose -> record.reading.id
            is HistoryRecord.Insulin -> record.record.id
            is HistoryRecord.Meal -> record.meal.id
            is HistoryRecord.Activity -> record.session.id
        }
    }
}
