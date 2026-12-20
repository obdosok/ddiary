package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySourceEvent
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.sleep.SleepSourceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class IngestionRouterSleepTest {
    private val now = 1_700_000_000_000L
    private val clock = FakeClock(epochMs = now)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val activityRepository = FakeActivityRepository()
    private val sleepRepository = FakeSleepRepository()
    private val catalogRepository = FixedInsulinCatalogRepository(emptyList())
    private val eventTime = EventTime(now - now % 60_000 - 60_000, 0)
    private val traceId = TraceId("trace-router-sleep")

    private fun router(withSleep: Boolean) = IngestionRouter(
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
        activity = ActivityEntryService(activityRepository, clock, idGenerator, logger),
        sleep = if (withSleep) SleepEntryService(sleepRepository, clock, idGenerator, logger) else null,
    )

    @Test
    fun routesSleepEventsToTheSleepServiceAndLeavesOtherRoutesAlone() = runTest {
        val bad = sleep("bad", endMs = eventTime.utcEpochMs)
        val events = listOf<SourceEvent>(glucose("g1"), sleep("z1"), activity(), bad)

        val result = router(withSleep = true).route(events, traceId)

        assertEquals(RouteResult(written = 3, ignored = 0, skipped = 1, unmatchedProduct = 0), result)
        assertEquals(1, glucoseRepository.importBatches.size)
        assertEquals(1, activityRepository.importBatches.size)
        assertEquals(1, sleepRepository.importBatches.size)
        assertEquals(listOf("z1"), sleepRepository.observeSessions(0, Long.MAX_VALUE).first().map { it.externalId })
    }

    @Test
    fun countsSleepEventsAsSkippedWhenNoSleepServiceIsWired() = runTest {
        val result = router(withSleep = false).route(listOf(sleep("z1"), glucose("g1")), traceId)

        assertEquals(RouteResult(written = 1, ignored = 0, skipped = 1, unmatchedProduct = 0), result)
        assertTrue(sleepRepository.importBatches.isEmpty())
    }

    @Test
    fun batchWithoutSleepEventsNeverTouchesTheSleepRepository() = runTest {
        router(withSleep = true).route(listOf(glucose("g1")), traceId)

        assertTrue(sleepRepository.importBatches.isEmpty())
    }

    private fun glucose(externalId: String): GlucoseSourceEvent = GlucoseSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        mgDl = 120.0,
    )

    private fun activity() = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = "a1",
        start = eventTime,
        endUtcMs = eventTime.utcEpochMs + 60_000,
        type = ActivityType.WALKING,
    )

    private fun sleep(externalId: String, endMs: Long = eventTime.utcEpochMs + 60_000) = SleepSourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = eventTime,
        endUtcMs = endMs,
    )
}
