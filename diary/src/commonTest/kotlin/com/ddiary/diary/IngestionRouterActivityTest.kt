package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.GlucoseSourceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class IngestionRouterActivityTest {
    private val now = 1_700_000_000_000L
    private val clock = FakeClock(epochMs = now)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val activityRepository = FakeActivityRepository()
    private val catalogRepository = FixedInsulinCatalogRepository(emptyList())
    private val eventTime = EventTime(now - now % 60_000 - 60_000, 0)
    private val traceId = TraceId("trace-router-activity")

    private fun router(withActivity: Boolean) = IngestionRouter(
        glucose = GlucoseEntryService(glucoseRepository, clock, idGenerator, logger),
        insulin = InsulinEntryService(
            repository = insulinRepository,
            catalogRepository = catalogRepository,
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulinRepository),
            clock = clock,
            idGenerator = idGenerator,
            logger = logger,
        ),
        meal = MealEntryService(mealRepository, clock, idGenerator, logger),
        activity = if (withActivity) ActivityEntryService(activityRepository, clock, idGenerator, logger) else null,
    )

    @Test
    fun routesActivityEventsToTheActivityServiceAndLeavesOtherRoutesAlone() = runTest {
        val events = listOf<SourceEvent>(
            glucose("g1"),
            sample(70.0),
            session(),
            sample(5.0),
        )

        val result = router(withActivity = true).route(events, traceId)

        assertEquals(RouteResult(written = 3, ignored = 0, skipped = 1, unmatchedProduct = 0), result)
        assertEquals(1, glucoseRepository.importBatches.size)
        assertEquals(1, activityRepository.importBatches.size)
        assertEquals(2, activityRepository.importBatches.single().size)
        assertEquals(1, activityRepository.observeSessions(0, Long.MAX_VALUE).first().size)
    }

    @Test
    fun countsActivityEventsAsSkippedWhenNoActivityServiceIsWired() = runTest {
        val result = router(withActivity = false).route(listOf(sample(70.0), session(), glucose("g1")), traceId)

        assertEquals(RouteResult(written = 1, ignored = 0, skipped = 2, unmatchedProduct = 0), result)
        assertTrue(activityRepository.importBatches.isEmpty())
    }

    @Test
    fun batchWithoutActivityEventsNeverTouchesTheActivityRepository() = runTest {
        router(withActivity = true).route(listOf(glucose("g1")), traceId)

        assertTrue(activityRepository.importBatches.isEmpty())
    }

    private fun glucose(externalId: String): GlucoseSourceEvent = GlucoseSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        mgDl = 120.0,
    )

    private fun sample(value: Double) = ActivitySourceEvent.Sample(
        source = SourceId.HEALTH_CONNECT,
        metric = ActivityMetric.HEART_RATE,
        minuteStart = eventTime,
        value = value,
    )

    private fun session() = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = "s1",
        start = eventTime,
        endUtcMs = eventTime.utcEpochMs + 60_000,
        type = ActivityType.WALKING,
    )
}
