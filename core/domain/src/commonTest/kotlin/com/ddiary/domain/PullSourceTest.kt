package com.ddiary.domain

import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MealSourceEvent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PullSourceTest {

    private class FakePullSource(
        private val fetch: (Int?) -> PullResult<Int>,
    ) : PullSource<Int> {
        val requestedCursors = mutableListOf<Int?>()

        override suspend fun fetchSince(cursor: Int?): PullResult<Int> {
            requestedCursors += cursor
            return fetch(cursor)
        }
    }

    private val time = EventTime(utcEpochMs = 1_785_089_820_000L, utcOffsetSeconds = 7_200)

    private fun sampleEvents(): List<SourceEvent> = listOf(
        GlucoseSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = "glucose:1",
            sourceRevision = 1,
            eventTime = time,
            mgDl = 130.293_458_254_141,
            sourceChannel = "libre_ble",
        ),
        InsulinSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = "insulin:1",
            sourceRevision = 2,
            eventTime = time,
            units = InsulinUnits(4.5),
            kind = InsulinKind.BOLUS,
            product = "rapid-acting",
        ),
        MealSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = "meal:1",
            sourceRevision = 1,
            eventTime = time,
            text = "beet soup",
            reportedCarbsGrams = 41.0,
            carbsSource = CarbsSource.MANUAL,
            analysis = "",
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
        ),
        MealSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "meal:2",
            sourceRevision = 3,
            eventTime = time,
        ),
    )

    @Test
    fun emitsAPageOfSourceNeutralEventsForEveryEntity() = runTest {
        val events = sampleEvents()
        val source = FakePullSource {
            PullResult.Page(
                PullBatch(events = events, nextCursor = 1055, hasMore = true, skipped = 0),
            )
        }

        val result = source.fetchSince(null)
        val page = assertIs<PullResult.Page<Int>>(result).batch

        assertEquals(listOf<Int?>(null), source.requestedCursors)
        assertEquals(events, page.events)
        assertEquals(1055, page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(0, page.skipped)
        assertEquals(listOf(false, false, false, true), page.events.map { it.isDeleted })
        assertEquals(time, page.events.first().eventTime)
        assertEquals(SourceId.LOCAL_COMPANION, page.events.first().source)
        assertEquals("glucose:1", page.events.first().externalId)
        assertEquals(1L, page.events.first().sourceRevision)

        val glucose = assertIs<GlucoseSourceEvent.Active>(page.events[0])
        assertEquals(130.293_458_254_141, glucose.mgDl)
        assertEquals("libre_ble", glucose.sourceChannel)
        val insulin = assertIs<InsulinSourceEvent.Active>(page.events[1])
        assertEquals(InsulinUnits(4.5), insulin.units)
        assertEquals(InsulinKind.BOLUS, insulin.kind)
        assertEquals("rapid-acting", insulin.product)
        val meal = assertIs<MealSourceEvent.Active>(page.events[2])
        assertEquals("beet soup", meal.text)
        assertEquals(41.0, meal.reportedCarbsGrams)
        assertEquals(CarbsSource.MANUAL, meal.carbsSource)
        assertEquals("", meal.analysis)
        assertEquals(12.5, meal.reportedProteinGrams)
        assertEquals(3.0, meal.reportedFatGrams)
    }

    @Test
    fun returnsTheLastPageWithHasMoreFalse() = runTest {
        val source = FakePullSource {
            PullResult.Page(
                PullBatch(events = emptyList(), nextCursor = 1055, hasMore = false, skipped = 2),
            )
        }

        val page = assertIs<PullResult.Page<Int>>(source.fetchSince(1054)).batch

        assertEquals(listOf<Int?>(1054), source.requestedCursors)
        assertTrue(page.events.isEmpty())
        assertEquals(1055, page.nextCursor)
        assertEquals(false, page.hasMore)
        assertEquals(2, page.skipped)
    }

    @Test
    fun mealSourceEventDefaultsReportedProteinAndFatToNull() {
        val meal = MealSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = "meal:2",
            sourceRevision = 1,
            eventTime = time,
            text = "beet soup",
        )

        assertNull(meal.reportedProteinGrams)
        assertNull(meal.reportedFatGrams)
    }

    @Test
    fun reportsANewSourceInstallationWithoutACursor() = runTest {
        val source = FakePullSource { PullResult.NewSourceInstallation }

        val result = source.fetchSince(1054)

        assertSame(PullResult.NewSourceInstallation, result)
        assertEquals(listOf<Int?>(1054), source.requestedCursors)
    }

    @Test
    fun surfacesATypedDomainErrorWithoutACursor() = runTest {
        val cause = IllegalStateException("unreachable")
        val source = FakePullSource { throw DomainError.Unavailable(cause) }

        val error = assertFailsWith<DomainError.Unavailable> { source.fetchSince(1054) }

        assertSame(cause, error.cause)
        assertEquals(listOf<Int?>(1054), source.requestedCursors)
    }

    @Test
    fun deletedEventsCarryOnlyIdentificationAndTimestamps() {
        val deletedGlucose = GlucoseSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "glucose:1",
            sourceRevision = 4,
            eventTime = time,
        )
        val deletedInsulin = InsulinSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "insulin:1",
            sourceRevision = 3,
            eventTime = time,
        )
        val deletedMeal = MealSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "meal:1",
            eventTime = time,
        )

        assertTrue(deletedGlucose.isDeleted)
        assertTrue(deletedInsulin.isDeleted)
        assertTrue(deletedMeal.isDeleted)
        assertEquals(4L, deletedGlucose.sourceRevision)
        assertNull(deletedMeal.sourceRevision)
        assertEquals("insulin:1", deletedInsulin.externalId)
        assertEquals(time, deletedMeal.eventTime)
    }
}
