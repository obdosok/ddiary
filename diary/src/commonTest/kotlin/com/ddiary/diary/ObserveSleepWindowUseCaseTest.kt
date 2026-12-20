package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSourceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveSleepWindowUseCaseTest {
    private val now = 1_700_000_000_000L
    private val base = now - now % MIN
    private val repository = FakeSleepRepository()
    private val service = SleepEntryService(repository, FakeClock(now), SequentialIdGenerator(), FakeLogger())
    private val useCase = ObserveSleepWindowUseCase(repository)
    private val traceId = TraceId("trace-window")

    @Test
    fun sessionsAreReadByOverlapWithTheWindowIncludingEdges() = runTest {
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
                session("around", from - MIN, to + MIN),
            ),
            traceId,
        )

        val ids = useCase(from..to).first().map { it.externalId }.toSet()

        assertEquals(
            setOf("straddle-start", "straddle-end", "touch-start", "touch-end", "inside", "around"),
            ids,
        )
    }

    @Test
    fun hidesSoftDeletedSessionsAndOrdersByStart() = runTest {
        service.importBatch(
            listOf(
                session("b", base - 2 * MIN, base - MIN),
                session("a", base - 4 * MIN, base - 3 * MIN),
                session("c", base - 6 * MIN, base - 5 * MIN),
            ),
            traceId,
        )
        val gone = repository.observeSessions(0, Long.MAX_VALUE).first().first { it.externalId == "c" }
        repository.deleteSession(gone.id, now)

        val sessions = useCase((base - 10 * MIN)..base).first()

        assertEquals(listOf("a", "b"), sessions.map { it.externalId })
    }

    @Test
    fun emptyRangeGivesEmptyList() = runTest {
        assertTrue(useCase(0L..1L).first().isEmpty())
    }

    private fun session(externalId: String, startMs: Long, endMs: Long) = SleepSourceEvent.Session(
        source = SourceId.HEALTH_CONNECT,
        externalId = externalId,
        start = EventTime(startMs, 0),
        endUtcMs = endMs,
    )

    private companion object {
        const val MIN = 60_000L
    }
}
