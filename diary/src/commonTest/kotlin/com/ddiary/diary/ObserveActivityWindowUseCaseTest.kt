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
    private val base = now - now % MIN
    private val repository = FakeActivityRepository()
    private val service = ActivityEntryService(repository, FakeClock(now), SequentialIdGenerator(), FakeLogger())
    private val useCase = ObserveActivityWindowUseCase(repository)
    private val traceId = TraceId("trace-window")

    @Test
    fun returnsSamplesInsideTheRangeIncludingEdgesAndHidesDeletedSessions() = runTest {
        service.importBatch(
            listOf(
                sample(base - 5 * MIN),
                sample(base - 4 * MIN),
                sample(base - 3 * MIN),
                sample(base - 2 * MIN),
                session("a", base - 5 * MIN, base - 5 * MIN + 500),
                session("b", base - 3 * MIN, base - 3 * MIN + 500),
            ),
            traceId,
        )
        val deleted = repository.observeSessions(0, Long.MAX_VALUE).first().first { it.externalId == "b" }
        service.delete(deleted.id, traceId)

        val window = useCase((base - 5 * MIN)..(base - 3 * MIN)).first()

        assertEquals(
            listOf(base - 5 * MIN, base - 4 * MIN, base - 3 * MIN),
            window.samples.map { it.minuteStart.utcEpochMs },
        )
        assertEquals(listOf("a"), window.sessions.map { it.externalId })
    }

    @Test
    fun sessionsAreReadByOverlapWithTheWindow() = runTest {
        val from = base - 10 * MIN
        val to = base - 5 * MIN
        service.importBatch(
            listOf(
                session("before", from - 3 * MIN, from - 1),
                session("after", to + 1, to + MIN),
                session("straddle-start", from - 3 * MIN, from + MIN),
                session("straddle-end", to - MIN, to + 3 * MIN),
                session("touch-start", from - 3 * MIN, from),
                session("touch-end", to, to + MIN),
                session("inside", from + MIN, from + 2 * MIN),
            ),
            traceId,
        )

        val ids = useCase(from..to).first().sessions.map { it.externalId }.toSet()

        assertEquals(setOf("straddle-start", "straddle-end", "touch-start", "touch-end", "inside"), ids)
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

    private fun session(externalId: String, startMs: Long, endMs: Long) = ActivitySourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = EventTime(startMs, 0),
        endUtcMs = endMs,
        type = ActivityType.OTHER,
    )

    private companion object {
        const val MIN = 60_000L
    }
}
