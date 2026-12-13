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
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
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
        val failure = runCatching { repository.save(reading) }.exceptionOrNull()
        if (failure != null) {
            if (!isLoggableFailure(failure)) throw failure
            throw storageFailure(failure, traceId)
        }
        return reading
    }

    private fun buildReading(input: GlucoseInput): GlucoseReading {
        val status = classify(input)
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

    private fun classify(input: GlucoseInput): GlucosePlausibilityStatus {
        // A canonical GlucoseValue cannot represent these raw values for any source
        // (docs/specs/0001-core-domain.md), so rejection precedes LO/HI classification.
        if (!input.mgDl.isFinite() || input.mgDl <= 0.0) {
            throw DomainError.Validation(DomainError.Field.GLUCOSE_VALUE)
        }
        val status = classifyGlucosePlausibility(
            RawGlucoseReading(mgDl = input.mgDl, source = input.source, sourceFlag = input.sourceFlag),
        )
        if (status == GlucosePlausibilityStatus.OUT_OF_RANGE && !input.outOfRangeConfirmed) {
            throw DomainError.Validation(DomainError.Field.OUT_OF_RANGE_CONFIRMATION)
        }
        return status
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
        val GLUCOSE_WRITE_FAILED = LogEventCode("diary.glucose_write_failed")
    }
}
