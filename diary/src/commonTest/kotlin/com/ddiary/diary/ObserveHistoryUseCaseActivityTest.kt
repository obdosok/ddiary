package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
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
class ObserveHistoryUseCaseActivityTest {
    private val clock = FakeClock(epochMs = NOW)
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val meal = FakeMealRepository()
    private val activity = FakeActivityRepository()
    private val useCase = ObserveHistoryUseCase(glucose, insulin, meal, activity, clock)

    @Test
    fun sessionsInterleaveWithOtherKindsByStartTimeNewestFirst() = runTest {
        glucose.emit(listOf(reading("glucose", NOW - 1 * HOUR_MS)))
        insulin.save(dose("insulin", NOW - 3 * HOUR_MS))
        activity.saveSession(session("run", NOW - 2 * HOUR_MS), NOW)
        activity.saveSession(session("walk", NOW - 4 * HOUR_MS), NOW)

        val feed = useCase.observe().first()

        assertEquals(listOf("glucose", "run", "insulin", "walk"), feed.recordIds())
        assertTrue(feed.days.single().records[1] is HistoryRecord.Activity)
    }

    @Test
    fun sessionGroupsByItsOwnStartLocalDay() = runTest {
        val start = NOW - 2 * HOUR_MS
        activity.saveSession(session("shifted", start, offsetSeconds = -10 * 3_600), NOW)
        glucose.emit(listOf(reading("plain", start)))

        val feed = useCase.observe().first()

        assertEquals(2, feed.days.size)
        assertEquals(listOf("plain"), feed.days.first().records.map { it.id })
        assertEquals(listOf("shifted"), feed.days.last().records.map { it.id })
    }

    @Test
    fun firstPageEdgeIsInclusiveAndEarlierStartsAreOlderEvenWhenTheyRunIntoThePage() = runTest {
        activity.saveSession(session("edge", NOW - WEEK_MS), NOW)
        activity.saveSession(session("straddling", NOW - WEEK_MS - 10 * MINUTE_MS, minutes = 60), NOW)

        val feed = useCase.observe().first()

        assertEquals(listOf("edge"), feed.recordIds())
        assertTrue(feed.hasMore)
    }

    @Test
    fun loadEarlierAddsPreviousSevenDaysOfSessionsUntilNothingIsOlder() = runTest {
        activity.saveSession(session("p1", NOW - DAY_MS), NOW)
        activity.saveSession(session("p2", NOW - 8 * DAY_MS), NOW)
        val pages = MutableStateFlow(1)
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe(pages).collect { emissions += it }
        }

        assertEquals(listOf("p1"), emissions.last().recordIds())
        assertTrue(emissions.last().hasMore)

        pages.value = 2

        assertEquals(listOf("p1", "p2"), emissions.last().recordIds())
        assertFalse(emissions.last().hasMore)
        job.cancel()
    }

    @Test
    fun deletedSessionsAreHiddenAndARestoredOneReturns() = runTest {
        activity.saveSession(session("kept", NOW - HOUR_MS), NOW)
        activity.saveSession(session("gone", NOW - 2 * HOUR_MS), NOW)
        activity.saveSession(session("old-gone", NOW - 9 * DAY_MS), NOW)
        activity.deleteSession("old-gone", NOW)
        val emissions = mutableListOf<HistoryFeed>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase.observe().collect { emissions += it }
        }

        activity.deleteSession("gone", NOW)

        assertEquals(listOf("kept"), emissions.last().recordIds())
        assertFalse(emissions.last().hasMore)

        activity.restoreSession("gone")

        assertEquals(listOf("kept", "gone"), emissions.last().recordIds())
        job.cancel()
    }

    @Test
    fun importedSessionsAreListedLikeManualOnes() = runTest {
        activity.saveSession(session("hc", NOW - HOUR_MS, source = SourceId.HEALTH_CONNECT), NOW)

        val feed = useCase.observe().first()

        assertEquals(listOf("hc"), feed.recordIds())
    }

    private fun session(
        id: String,
        startUtcMs: Long,
        minutes: Int = 30,
        offsetSeconds: Int = 0,
        source: SourceId = SourceId.MANUAL,
    ) = ActivitySession(
        id = id,
        start = EventTime(startUtcMs, offsetSeconds),
        endUtcMs = startUtcMs + minutes * MINUTE_MS,
        type = ActivityType.RUNNING,
        intensity = null,
        note = null,
        source = source,
        externalId = if (source == SourceId.MANUAL) null else "ext-$id",
    )

    private fun reading(id: String, utcEpochMs: Long, offsetSeconds: Int = 0) = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun dose(id: String, utcEpochMs: Long) = InsulinRecord(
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

    private companion object {
        const val MINUTE_MS = 60 * 1_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
        const val WEEK_MS = 7 * DAY_MS
        const val NOW = 1_800_000_000_000L
    }
}
