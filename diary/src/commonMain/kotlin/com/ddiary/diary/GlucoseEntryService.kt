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
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.glucose.GlucoseSourceFlag
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.RawGlucoseReading
import com.ddiary.domain.glucose.classifyGlucosePlausibility
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sole glucose write path for manual entry and automatic sources, so validation, classification and
 * provenance cannot diverge between them (ADR 0007; docs/specs/0004-diary.md). Storage failures are
 * logged redacted with the caller's `TraceId` (ADR 0008).
 */
class GlucoseEntryService(
    private val repository: GlucoseRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun record(input: GlucoseInput, traceId: TraceId): GlucoseReading {
        val reading = buildReading(input)
        persist(traceId) { repository.save(reading) }
        return reading
    }

    suspend fun importBatch(events: List<GlucoseSourceEvent>, traceId: TraceId): GlucoseImportResult {
        val now = clock.nowUtcEpochMs()
        var skippedInvalid = 0
        var skippedFuture = 0
        val writes = mutableListOf<GlucoseImportWrite>()
        for (event in events) {
            when (event) {
                is GlucoseSourceEvent.Active -> when {
                    // A canonical GlucoseValue cannot represent non-finite or non-positive raw
                    // values for any source (docs/specs/0001-core-domain.md), so the import skips
                    // and counts them instead of failing the batch.
                    !event.mgDl.isFinite() || event.mgDl <= 0.0 -> skippedInvalid++
                    // Source clocks may run slightly ahead; more than 60 s is a bad event and is
                    // skipped without failing the batch (docs/specs/0004-diary.md).
                    event.eventTime.utcEpochMs > now + MAX_FUTURE_SKEW_MS -> skippedFuture++
                    else -> writes += GlucoseImportWrite.Active(buildImportedReading(event, now))
                }
                is GlucoseSourceEvent.Deleted -> writes += GlucoseImportWrite.Deleted(
                    source = event.source,
                    externalId = event.externalId,
                    sourceRevision = event.sourceRevision,
                    updatedAtMs = now,
                    deletedAtMs = now,
                )
            }
        }
        if (writes.isEmpty()) {
            return GlucoseImportResult(
                written = 0,
                ignored = 0,
                skippedInvalid = skippedInvalid,
                skippedFuture = skippedFuture,
            )
        }
        val result = persist(traceId) { repository.importBatch(writes) }
        return GlucoseImportResult(result.written, result.ignored, skippedInvalid, skippedFuture)
    }

    suspend fun edit(id: String, input: GlucoseEdit, traceId: TraceId): GlucoseReading {
        val existing = persist(traceId) { repository.findActiveById(id) } ?: throw DomainError.NotFound()
        validateEventTime(input.eventTime)
        // A time-only edit keeps the stored status, including LO/HI flags the edit input cannot carry
        // (docs/specs/0004-diary.md).
        val status = if (input.mgDl == existing.value.mgDl) {
            existing.status
        } else {
            classify(input.mgDl, existing.source, null, input.outOfRangeConfirmed)
        }
        val updated = existing.copy(
            value = GlucoseValue.fromMgDl(input.mgDl),
            status = status,
            eventTime = input.eventTime,
            updatedAtMs = clock.nowUtcEpochMs(),
        )
        persist(traceId) { repository.update(updated) }
        return updated
    }

    private fun buildReading(input: GlucoseInput): GlucoseReading {
        validateEventTime(input.eventTime)
        val status = classify(input.mgDl, input.source, input.sourceFlag, input.outOfRangeConfirmed)
        return GlucoseReading(
            id = idGenerator.nextId(),
            value = GlucoseValue.fromMgDl(input.mgDl),
            status = status,
            eventTime = input.eventTime,
            source = input.source,
            externalId = input.externalId,
            updatedAtMs = clock.nowUtcEpochMs(),
        )
    }

    private fun buildImportedReading(event: GlucoseSourceEvent.Active, now: Long): GlucoseReading {
        val status = classifyGlucosePlausibility(RawGlucoseReading(mgDl = event.mgDl, source = event.source))
        return GlucoseReading(
            id = idGenerator.nextId(),
            value = GlucoseValue.fromMgDl(event.mgDl),
            status = status,
            eventTime = event.eventTime,
            source = event.source,
            externalId = event.externalId,
            updatedAtMs = now,
            sourceRevision = event.sourceRevision,
            sourceChannel = event.sourceChannel,
        )
    }

    private fun validateEventTime(eventTime: EventTime) {
        if (eventTime.utcEpochMs > clock.nowUtcEpochMs()) {
            throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        }
    }

    private fun classify(
        mgDl: Double,
        source: SourceId,
        sourceFlag: GlucoseSourceFlag?,
        outOfRangeConfirmed: Boolean,
    ): GlucosePlausibilityStatus {
        // A canonical GlucoseValue cannot represent these raw values for any source
        // (docs/specs/0001-core-domain.md), so rejection precedes LO/HI classification.
        if (!mgDl.isFinite() || mgDl <= 0.0) {
            throw DomainError.Validation(DomainError.Field.GLUCOSE_VALUE)
        }
        val status = classifyGlucosePlausibility(
            RawGlucoseReading(mgDl = mgDl, source = source, sourceFlag = sourceFlag),
        )
        if (status == GlucosePlausibilityStatus.OUT_OF_RANGE && !outOfRangeConfirmed) {
            throw DomainError.Validation(DomainError.Field.OUT_OF_RANGE_CONFIRMATION)
        }
        return status
    }

    private suspend fun <T> persist(traceId: TraceId, action: suspend () -> T): T {
        val result = runCatching { action() }
        val failure = result.exceptionOrNull()
        if (failure != null) {
            if (!isLoggableFailure(failure)) throw failure
            throw storageFailure(failure, traceId)
        }
        return result.getOrThrow()
    }

    private fun storageFailure(failure: Throwable, traceId: TraceId): DomainError.Storage {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = GLUCOSE_WRITE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        return DomainError.Storage(failure)
    }

    /**
     * Cancellation and fatal [Error] are control flow, not failures, so they are never logged as one
     * (ADR 0008 Decision 7 amendment).
     */
    private fun isLoggableFailure(cause: Throwable): Boolean = cause !is CancellationException && cause !is Error

    private companion object {
        const val MAX_FUTURE_SKEW_MS = 60_000L
        val GLUCOSE_WRITE_FAILED = LogEventCode("diary.glucose_write_failed")
    }
}
