package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ActivityEntryServiceTest {
    private val now = 1_700_000_000_000L
    private val clock = FakeClock(epochMs = now)
    private val logger = FakeLogger()
    private val repository = FakeActivityRepository()
    private val service = ActivityEntryService(repository, clock, SequentialIdGenerator(), logger)
    private val traceId = TraceId("trace-activity")

    @Test
    fun savesManualSessionWithProvenanceAndTrimmedNote() = runTest {
        val start = EventTime(now - 3_600_000L, 7_200)

        val session = service.save(
            ActivityInput(ActivityType.RUNNING, start, 30, ActivityIntensity.VIGOROUS, "  intervals  "),
            traceId,
        )

        assertEquals("id-1", session.id)
        assertEquals(start, session.start)
        assertEquals(start.utcEpochMs + 30 * 60_000L, session.endUtcMs)
        assertEquals(ActivityType.RUNNING, session.type)
        assertEquals(ActivityIntensity.VIGOROUS, session.intensity)
        assertEquals("intervals", session.note)
        assertEquals(SourceId.MANUAL, session.source)
        assertNull(session.externalId)
        assertEquals(session, repository.findActiveById("id-1"))
        assertEquals(now, repository.updatedAt["id-1"])
    }

    @Test
    fun blankNoteIsStoredAsNull() = runTest {
        val session = service.save(input(note = "   "), traceId)
        assertNull(session.note)
    }

    @Test
    fun durationBoundsAreExact() = runTest {
        // The start is 721 minutes back so even the longest session ends in the past.
        val start = EventTime(now - 721 * MINUTE, 0)
        assertEquals(start.utcEpochMs + MINUTE, service.save(input(start = start, minutes = 1), traceId).endUtcMs)
        assertEquals(
            start.utcEpochMs + 720 * MINUTE,
            service.save(input(start = start, minutes = 720), traceId).endUtcMs,
        )
        listOf(0, 721, -5).forEach { minutes ->
            assertRejected(DomainError.Field.ACTIVITY_DURATION) {
                service.save(input(start = start, minutes = minutes), traceId)
            }
        }
    }

    @Test
    fun startInTheFutureIsRejectedButNowIsAccepted() = runTest {
        assertRejected(DomainError.Field.EVENT_TIME) {
            service.save(input(start = EventTime(now + 1, 0), minutes = 1), traceId)
        }
        // A start of exactly now with a positive duration ends in the future.
        assertRejected(DomainError.Field.ACTIVITY_DURATION) {
            service.save(input(start = EventTime(now, 0), minutes = 1), traceId)
        }
    }

    @Test
    fun endInTheFutureIsRejectedButEndingNowIsAccepted() = runTest {
        val endsNow = EventTime(now - 10 * MINUTE, 0)
        assertEquals(now, service.save(input(start = endsNow, minutes = 10), traceId).endUtcMs)
        assertRejected(DomainError.Field.ACTIVITY_DURATION) {
            service.save(input(start = endsNow, minutes = 11), traceId)
        }
    }

    @Test
    fun noteLengthBoundIsExact() = runTest {
        assertEquals(200, service.save(input(note = "n".repeat(200)), traceId).note?.length)
        assertRejected(DomainError.Field.ACTIVITY_NOTE) { service.save(input(note = "n".repeat(201)), traceId) }
    }

    @Test
    fun rejectedInputWritesNothing() = runTest {
        assertRejected(DomainError.Field.ACTIVITY_DURATION) { service.save(input(minutes = 0), traceId) }
        assertNull(repository.findActiveById("id-1"))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun editKeepsIdSourceAndExternalIdAndRefreshesUpdatedAt() = runTest {
        val saved = service.save(input(), traceId)
        clock.epochMs = now + 5
        val start = EventTime(now - 2 * 3_600_000L, 3_600)

        val edited = service.edit(
            saved.id,
            ActivityInput(ActivityType.CYCLING, start, 45, ActivityIntensity.LIGHT, "ride"),
            traceId,
        )

        assertEquals(saved.id, edited.id)
        assertEquals(SourceId.MANUAL, edited.source)
        assertEquals(ActivityType.CYCLING, edited.type)
        assertEquals(start, edited.start)
        assertEquals(start.utcEpochMs + 45 * MINUTE, edited.endUtcMs)
        assertEquals(edited, repository.findActiveById(saved.id))
        assertEquals(now + 5, repository.updatedAt[saved.id])
    }

    @Test
    fun editAppliesNewRecordValidation() = runTest {
        val saved = service.save(input(), traceId)
        assertRejected(DomainError.Field.ACTIVITY_NOTE) {
            service.edit(saved.id, input(note = "n".repeat(201)), traceId)
        }
        assertRejected(DomainError.Field.ACTIVITY_DURATION) { service.edit(saved.id, input(minutes = 721), traceId) }
        assertRejected(DomainError.Field.EVENT_TIME) {
            service.edit(saved.id, input(start = EventTime(now + 1, 0)), traceId)
        }
        assertEquals(saved, repository.findActiveById(saved.id))
    }

    @Test
    fun importedSessionCannotBeEditedButCanBeDeleted() = runTest {
        val imported = ActivitySession(
            id = "imp",
            start = EventTime(now - 3_600_000L, 0),
            endUtcMs = now - 1_800_000L,
            type = ActivityType.RUNNING,
            intensity = null,
            note = null,
            source = SourceId.HEALTH_CONNECT,
            externalId = "hc-1",
        )
        repository.saveSession(imported, now)

        assertRejected(DomainError.Field.ACTIVITY_SOURCE) { service.edit("imp", input(), traceId) }
        assertEquals(imported, repository.findActiveById("imp"))
        assertEquals(now, repository.updatedAt["imp"])

        service.delete("imp", traceId)
        assertNull(repository.findActiveById("imp"))
    }

    @Test
    fun editOrDeleteOfMissingOrDeletedSessionIsNotFound() = runTest {
        assertFailsWith<DomainError.NotFound> { service.edit("nope", input(), traceId) }
        assertFailsWith<DomainError.NotFound> { service.delete("nope", traceId) }
        val saved = service.save(input(), traceId)
        service.delete(saved.id, traceId)
        assertNull(repository.findActiveById(saved.id))
        assertFailsWith<DomainError.NotFound> { service.edit(saved.id, input(), traceId) }
        assertFailsWith<DomainError.NotFound> { service.delete(saved.id, traceId) }
    }

    @Test
    fun restoreBringsADeletedSessionBackAndRejectsAnActiveOrMissingOne() = runTest {
        val saved = service.save(input(), traceId)
        assertFailsWith<DomainError.NotFound> { service.restore(saved.id, traceId) }
        assertFailsWith<DomainError.NotFound> { service.restore("nope", traceId) }

        service.delete(saved.id, traceId)
        service.restore(saved.id, traceId)

        assertEquals(saved, repository.findActiveById(saved.id))
        assertFailsWith<DomainError.NotFound> { service.restore(saved.id, traceId) }
    }

    @Test
    fun hiddenImportedSessionStaysHiddenOnReimportAndRestoreShowsIt() = runTest {
        val write = ActivityImportWrite.Session(
            ActivitySession(
                "imp", EventTime(now - 7_200_000L, 0), now - 3_600_000L, ActivityType.WALKING, null, null,
                SourceId("health_connect"), "e-1",
            ),
            sourceRevision = 1,
            updatedAtMs = now,
        )
        repository.importBatch(listOf(write))
        service.delete("imp", traceId)

        repository.importBatch(listOf(write))
        assertNull(repository.findActiveById("imp"))

        service.restore("imp", traceId)
        assertEquals("imp", repository.findActiveById("imp")?.id)
    }

    @Test
    fun restoreStorageFailureIsLoggedOnceWithoutHealthData() = runTest {
        val saved = service.save(input(note = "secret note"), traceId)
        service.delete(saved.id, traceId)
        logger.records.clear()
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> { service.restore(saved.id, traceId) }

        assertEquals(1, logger.records.size)
        assertEquals("diary.activity_write_failed", logger.records.single().eventCode.value)
        assertTrue(!logger.records.single().toString().contains("secret note"))
    }

    @Test
    fun storageFailureIsLoggedOnceWithoutHealthDataForEveryWrite() = runTest {
        val saved = service.save(input(note = "secret note"), traceId)
        logger.records.clear()
        repository.failure = IllegalStateException("disk full")

        assertFailsWith<DomainError.Storage> { service.save(input(note = "secret note"), traceId) }
        assertEquals(1, logger.records.size)
        assertFailsWith<DomainError.Storage> { service.edit(saved.id, input(), traceId) }
        assertEquals(2, logger.records.size)
        assertFailsWith<DomainError.Storage> { service.delete(saved.id, traceId) }
        assertEquals(3, logger.records.size)

        val record = logger.records.first()
        assertEquals("diary.activity_write_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(now, record.utcEpochMs)
        assertTrue(!record.toString().contains("secret note"))
    }

    @Test
    fun cancellationAndFatalErrorsAreRethrownUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        repository.failure = cancellation
        assertSame(cancellation, assertFailsWith<CancellationException> { service.save(input(), traceId) })
        val fatal = OutOfMemoryError("oom")
        repository.failure = fatal
        assertSame(fatal, assertFailsWith<OutOfMemoryError> { service.save(input(), traceId) })
        assertTrue(logger.records.isEmpty())
    }

    private suspend fun assertRejected(field: DomainError.Field, block: suspend () -> Unit) {
        assertEquals(field, assertFailsWith<DomainError.Validation> { block() }.field)
    }

    private fun input(
        start: EventTime = EventTime(now - 3_600_000L, 0),
        minutes: Int = 30,
        note: String? = null,
    ) = ActivityInput(ActivityType.WALKING, start, minutes, null, note)

    private companion object {
        const val MINUTE = 60_000L
    }
}
