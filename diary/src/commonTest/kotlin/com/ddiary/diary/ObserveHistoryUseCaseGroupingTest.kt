package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveHistoryUseCaseGroupingTest {
    private val clock = FakeClock(epochMs = NOW)
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val meal = FakeMealRepository()
    private val useCase = ObserveHistoryUseCase(glucose, insulin, meal, FakeActivityRepository(), clock)

    @Test
    fun emptyDiaryYieldsAnEmptyFeed() = runTest {
        val feed = useCase.observe().first()

        assertTrue(feed.days.isEmpty())
        assertFalse(feed.hasMore)
    }

    @Test
    fun mixedTypesAreOrderedNewestFirstByUtcInstantThenIdDescending() = runTest {
        glucose.emit(
            listOf(
                reading("g-old", NOW - 4 * HOUR_MS, 100.0),
                reading("tie-a", NOW - 2 * HOUR_MS, 110.0),
                reading("tie-b", NOW - 2 * HOUR_MS, 120.0),
            ),
        )
        insulin.emitDoses(listOf(dose("newest", NOW - HOUR_MS)))

        val feed = useCase.observe().first()

        assertEquals(listOf("newest", "tie-b", "tie-a", "g-old"), feed.recordIds())
    }

    @Test
    fun recordsAreGroupedByTheirOwnLocalDayAcrossUtcOffsets() = runTest {
        // 30 min before UTC midnight at +02:00 is 01:30 on the next local day;
        // 30 min after at -02:00 is 22:30 of the previous one.
        val utcMidnight = UTC_MIDNIGHT_MS
        val plusOffset = EventTime(utcEpochMs = utcMidnight - 30 * MINUTE_MS, utcOffsetSeconds = 7_200)
        val minusOffset = EventTime(utcEpochMs = utcMidnight + 30 * MINUTE_MS, utcOffsetSeconds = -7_200)
        clock.epochMs = utcMidnight + 12 * HOUR_MS
        glucose.emit(
            listOf(
                reading("minus", minusOffset.utcEpochMs, 100.0, offsetSeconds = minusOffset.utcOffsetSeconds),
                reading("plus", plusOffset.utcEpochMs, 120.0, offsetSeconds = plusOffset.utcOffsetSeconds),
            ),
        )

        val feed = useCase.observe().first()

        assertEquals(listOf(plusOffset.localEpochDay, minusOffset.localEpochDay), feed.days.map { it.localEpochDay })
        assertTrue(plusOffset.localEpochDay > minusOffset.localEpochDay)
        assertEquals(listOf("plus"), feed.days[0].recordIds())
        assertEquals(listOf("minus"), feed.days[1].recordIds())
    }

    @Test
    fun airShotsAreIncludedAndFlagged() = runTest {
        insulin.emitDoses(
            listOf(
                dose(
                    id = "air-shot",
                    utcEpochMs = NOW - 2 * HOUR_MS,
                    isAirShot = true,
                    source = SourceId.NFC_PEN,
                ).copy(
                    injectionSite = InjectionSite.ABDOMEN,
                    injectionSide = InjectionSide.LEFT,
                ),
            ),
        )

        val feed = useCase.observe().first()

        val record = assertIs<HistoryRecord.Insulin>(feed.days.single().records.single())
        assertTrue(record.record.isAirShot)
        assertEquals(SourceId.NFC_PEN, record.record.source)
        assertEquals(InjectionSite.ABDOMEN, record.record.injectionSite)
        assertEquals(InjectionSide.LEFT, record.record.injectionSide)
    }

    @Test
    fun mealsAreMergedWithGlucoseAndInsulinNewestFirst() = runTest {
        glucose.emit(listOf(reading("glucose", NOW - 3 * HOUR_MS, 100.0)))
        insulin.emitDoses(listOf(dose("insulin", NOW - HOUR_MS)))
        meal.emitMeals(listOf(mealReading("meal", NOW - 2 * HOUR_MS)))

        val feed = useCase.observe().first()

        assertEquals(listOf("insulin", "meal", "glucose"), feed.recordIds())
        val record = assertIs<HistoryRecord.Meal>(feed.days.single().records[1])
        assertEquals("meal", record.meal.id)
        assertEquals(41.0, record.meal.meal.reportedCarbsGrams)
    }

    @Test
    fun historySubscribesToTheManualGlucoseQueryOnly() = runTest {
        glucose.emit(
            listOf(
                reading("sensor", NOW - HOUR_MS, 130.0, source = SourceId.CGM_DIRECT),
                reading("manual", NOW - 2 * HOUR_MS, 124.0),
            ),
        )
        val failingReadings = object : GlucoseRepository by glucose {
            override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
                error("the all-sources glucose range query must not be used by History")
        }

        val failing = ObserveHistoryUseCase(failingReadings, insulin, meal, FakeActivityRepository(), clock)
        val feed = failing.observe().first()

        assertEquals(listOf("manual"), feed.recordIds())
    }

    @Test
    fun nonManualGlucoseReadingsStayOutOfHistory() = runTest {
        glucose.emit(
            listOf(
                reading("sensor", NOW - HOUR_MS, 130.0, source = SourceId.CGM_DIRECT),
                reading("manual", NOW - 2 * HOUR_MS, 124.0),
            ),
        )

        val feed = useCase.observe().first()

        assertEquals(listOf("manual"), feed.recordIds())
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        offsetSeconds: Int = 0,
        source: SourceId = SourceId.MANUAL,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun dose(
        id: String,
        utcEpochMs: Long,
        isAirShot: Boolean = false,
        source: SourceId = SourceId.MANUAL,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = source,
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

    private fun HistoryDay.recordIds(): List<String> = records.map { record ->
        when (record) {
            is HistoryRecord.Glucose -> record.reading.id
            is HistoryRecord.Insulin -> record.record.id
            is HistoryRecord.Activity -> record.session.id
            is HistoryRecord.Meal -> record.meal.id
        }
    }

    private companion object {
        const val MINUTE_MS = 60 * 1_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
        const val UTC_MIDNIGHT_MS = 20_000 * DAY_MS
        const val NOW = UTC_MIDNIGHT_MS + 12 * HOUR_MS
    }
}
