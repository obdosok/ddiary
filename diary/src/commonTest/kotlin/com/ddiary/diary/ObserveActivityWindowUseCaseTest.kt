package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent
import com.ddiary.domain.activity.ActivityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveActivityWindowUseCaseTest {
    private val now = 1_700_000_000_000L
    private val repository = FakeActivityRepository()
    private val service = ActivityEntryService(repository, FakeClock(now), SequentialIdGenerator(), FakeLogger())
    private val useCase = ObserveActivityWindowUseCase(repository)
    private val traceId = TraceId("trace-window")

    @Test
    fun returnsSamplesAndSessionsInsideTheRangeIncludingEdgesAndHidesDeleted() = runTest {
        service.importBatch(
            listOf(
                sample(now - 5_000),
                sample(now - 4_000),
                sample(now - 3_000),
                session("a", now - 5_000),
                session("b", now - 3_000),
                session("c", now - 2_000),
            ),
            traceId,
        )
        val deleted = repository.observeSessions(0, Long.MAX_VALUE).first().first { it.externalId == "b" }
        service.delete(deleted.id, traceId)

        val window = useCase((now - 5_000)..(now - 3_000)).first()

        assertEquals(listOf(now - 5_000, now - 4_000, now - 3_000), window.samples.map { it.minuteStart.utcEpochMs })
        assertEquals(listOf("a"), window.sessions.map { it.externalId })
    }

    @Test
    fun emptyRangeGivesEmptyWindow() = runTest {
        val window = useCase(0L..1L).first()

        assertTrue(window.samples.isEmpty())
        assertTrue(window.sessions.isEmpty())
    }

    private fun sample(ms: Long) = ActivitySourceEvent.Sample(
        source = SourceId.HEALTH_CONNECT,
        metric = ActivityMetric.STEPS,
        minuteStart = EventTime(ms, 0),
        value = 10.0,
    )

    private fun session(externalId: String, startMs: Long) = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = EventTime(startMs, 0),
        endUtcMs = startMs + 500,
        type = ActivityType.OTHER,
    )
}
