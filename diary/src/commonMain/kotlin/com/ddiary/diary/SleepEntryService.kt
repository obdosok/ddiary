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
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.domain.sleep.SleepSourceEvent
import kotlin.coroutines.cancellation.CancellationException

private val SLEEP_WRITE_FAILED = LogEventCode("diary.sleep_write_failed")
private const val MAX_FUTURE_SKEW_MS = 60_000L

/**
 * Sole sleep write path; sleep is import-only, there is no manual entry (ADR 0007;
 * docs/specs/0004-diary.md section 13). A rejected event and a storage failure are each logged once
 * with the caller's `TraceId` and no times, stages or ids (ADR 0008).
 */
class SleepEntryService(
    private val repository: SleepRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun importBatch(events: List<SleepSourceEvent>, traceId: TraceId): SleepImportResult {
        val now = clock.nowUtcEpochMs()
        var skippedInvalid = 0
        var skippedFuture = 0
        val writes = mutableListOf<SleepImportWrite>()
        for (event in events) {
            when (event) {
                is SleepSourceEvent.Session -> when {
                    !event.hasValidBounds() -> {
                        skippedInvalid++
                        logRejected(traceId)
                    }

                    event.start.utcEpochMs > now + MAX_FUTURE_SKEW_MS ||
                        event.endUtcMs > now + MAX_FUTURE_SKEW_MS -> {
                        skippedFuture++
                        logRejected(traceId)
                    }

                    else -> writes += SleepImportWrite.Session(sessionOf(event), event.sourceRevision, now)
                }

                is SleepSourceEvent.SessionDeleted -> writes += SleepImportWrite.SessionDeleted(
                    source = event.source,
                    externalId = event.externalId,
                    sourceRevision = event.sourceRevision,
                    updatedAtMs = now,
                    deletedAtMs = now,
                )
            }
        }
        if (writes.isEmpty()) return SleepImportResult(0, 0, skippedInvalid, skippedFuture)
        val result = persist(traceId) { repository.importBatch(writes) }
        return SleepImportResult(result.written, result.ignored, skippedInvalid, skippedFuture)
    }

    private fun sessionOf(event: SleepSourceEvent.Session) = SleepSession(
        id = idGenerator.nextId(),
        start = event.start,
        endUtcMs = event.endUtcMs,
        stages = event.stages,
        source = event.source,
        externalId = event.externalId,
    )

    private fun logRejected(traceId: TraceId) = log(traceId, Severity.WARN, null)

    // Cancellation and fatal Error are control flow, not failures (ADR 0008 Decision 7 amendment).
    private suspend fun <T> persist(traceId: TraceId, action: suspend () -> T): T {
        val result = runCatching { action() }
        val failure = result.exceptionOrNull()
        if (failure != null) {
            if (failure is CancellationException || failure is Error) throw failure
            log(traceId, Severity.ERROR, RedactedError.from(failure))
            throw DomainError.Storage(failure)
        }
        return result.getOrThrow()
    }

    private fun log(traceId: TraceId, severity: Severity, error: RedactedError?) = logger.log(
        LogRecord(
            traceId = traceId,
            utcEpochMs = clock.nowUtcEpochMs(),
            severity = severity,
            eventCode = SLEEP_WRITE_FAILED,
            error = error,
        ),
    )
}
