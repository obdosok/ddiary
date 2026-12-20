package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivitySourceEvent
import kotlin.coroutines.cancellation.CancellationException

private val ACTIVITY_WRITE_FAILED = LogEventCode("diary.activity_write_failed")
private const val MAX_FUTURE_SKEW_MS = 60_000L
private const val MS_PER_MINUTE = 60_000L
private const val MIN_DURATION_MINUTES = 1
private const val MAX_DURATION_MINUTES = 720
private const val MAX_NOTE_LENGTH = 200

/**
 * Sole activity write path for manual sessions and imports (ADR 0007; docs/specs/0004-diary.md
 * section 12). Storage failures are logged once, redacted, with the caller's `TraceId` and no
 * times, type, note or values (ADR 0008).
 */
class ActivityEntryService(
    private val repository: ActivityRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun save(input: ActivityInput, traceId: TraceId): ActivitySession {
        val now = clock.nowUtcEpochMs()
        val valid = validated(input, now)
        val session = ActivitySession(
            id = idGenerator.nextId(),
            start = input.start,
            endUtcMs = valid.endUtcMs,
            type = input.type,
            intensity = input.intensity,
            note = valid.note,
            source = SourceId.MANUAL,
            externalId = null,
        )
        persist(traceId) { repository.saveSession(session, now) }
        return session
    }

    suspend fun edit(id: String, input: ActivityInput, traceId: TraceId): ActivitySession {
        val existing = persist(traceId) { repository.findActiveById(id) } ?: throw DomainError.NotFound()
        if (existing.source != SourceId.MANUAL) throw DomainError.Validation(DomainError.Field.ACTIVITY_SOURCE)
        val now = clock.nowUtcEpochMs()
        val valid = validated(input, now)
        val updated = existing.copy(
            start = input.start,
            endUtcMs = valid.endUtcMs,
            type = input.type,
            intensity = input.intensity,
            note = valid.note,
        )
        persist(traceId) { repository.updateSession(updated, now) }
        return updated
    }

    suspend fun delete(id: String, traceId: TraceId) {
        val now = clock.nowUtcEpochMs()
        if (!persist(traceId) { repository.deleteSession(id, now) }) throw DomainError.NotFound()
    }

    suspend fun restore(id: String, traceId: TraceId) {
        if (!persist(traceId) { repository.restoreSession(id) }) throw DomainError.NotFound()
    }

    suspend fun importBatch(events: List<ActivitySourceEvent>, traceId: TraceId): ActivityImportResult {
        val now = clock.nowUtcEpochMs()
        var skippedInvalid = 0
        var skippedFuture = 0
        val writes = mutableListOf<ActivityImportWrite>()
        for (event in events) {
            when (event) {
                is ActivitySourceEvent.Sample -> when {
                    !event.isPlausible() -> skippedInvalid++
                    event.minuteStart.utcEpochMs > now + MAX_FUTURE_SKEW_MS -> skippedFuture++
                    else -> writes += ActivityImportWrite.Sample(sampleOf(event))
                }

                is ActivitySourceEvent.Session -> when {
                    !event.hasValidBounds() -> skippedInvalid++
                    event.start.utcEpochMs > now + MAX_FUTURE_SKEW_MS ||
                        event.endUtcMs > now + MAX_FUTURE_SKEW_MS -> skippedFuture++
                    else -> writes += ActivityImportWrite.Session(sessionOf(event), event.sourceRevision, now)
                }

                is ActivitySourceEvent.SessionDeleted -> writes += ActivityImportWrite.SessionDeleted(
                    source = event.source,
                    externalId = event.externalId,
                    sourceRevision = event.sourceRevision,
                    updatedAtMs = now,
                    deletedAtMs = now,
                )
            }
        }
        if (writes.isEmpty()) return ActivityImportResult(0, 0, skippedInvalid, skippedFuture)
        val result = persist(traceId) { repository.importBatch(writes) }
        return ActivityImportResult(result.written, result.ignored, skippedInvalid, skippedFuture)
    }

    private class ValidSession(val endUtcMs: Long, val note: String?)

    private fun validated(input: ActivityInput, now: Long): ValidSession {
        val endUtcMs = validatedEnd(input, now)
        val note = input.note?.trim()?.takeIf { it.isNotEmpty() }
        if (note != null && note.length > MAX_NOTE_LENGTH) {
            throw DomainError.Validation(DomainError.Field.ACTIVITY_NOTE)
        }
        return ValidSession(endUtcMs, note)
    }

    private fun validatedEnd(input: ActivityInput, now: Long): Long {
        if (input.start.utcEpochMs > now) throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        val inBounds = input.durationMinutes in MIN_DURATION_MINUTES..MAX_DURATION_MINUTES
        val endUtcMs = input.start.utcEpochMs + input.durationMinutes * MS_PER_MINUTE
        if (!inBounds || endUtcMs > now) throw DomainError.Validation(DomainError.Field.ACTIVITY_DURATION)
        return endUtcMs
    }

    private fun sampleOf(event: ActivitySourceEvent.Sample) = ActivitySample(
        metric = event.metric,
        minuteStart = event.minuteStart,
        value = event.value,
        source = event.source,
        sourceChannel = event.sourceChannel,
    )

    private fun sessionOf(event: ActivitySourceEvent.Session) = ActivitySession(
        id = idGenerator.nextId(),
        start = event.start,
        endUtcMs = event.endUtcMs,
        type = event.type,
        intensity = event.intensity,
        note = event.note?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_NOTE_LENGTH),
        source = event.source,
        externalId = event.externalId,
    )

    // Cancellation and fatal Error are control flow, not failures (ADR 0008 Decision 7 amendment).
    private suspend fun <T> persist(traceId: TraceId, action: suspend () -> T): T {
        val result = runCatching { action() }
        val failure = result.exceptionOrNull()
        if (failure != null) {
            if (failure is CancellationException || failure is Error) throw failure
            logger.log(
                LogRecord(
                    traceId = traceId,
                    utcEpochMs = clock.nowUtcEpochMs(),
                    severity = Severity.ERROR,
                    eventCode = ACTIVITY_WRITE_FAILED,
                    error = RedactedError.from(failure),
                ),
            )
            throw DomainError.Storage(failure)
        }
        return result.getOrThrow()
    }
}
