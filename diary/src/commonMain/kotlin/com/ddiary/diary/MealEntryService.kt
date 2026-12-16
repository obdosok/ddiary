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
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealSourceEvent
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sole meal write path for manual entry and automatic sources (ADR 0007; docs/specs/0004-diary.md).
 * This task wires the import path only: source events become revisioned meal writes with verbatim
 * text, optional reported whole-meal grams, opaque analysis, and zero components (the companion
 * sends none). Storage failures are logged redacted with the caller's `TraceId` (ADR 0008).
 */
class MealEntryService(
    private val repository: MealRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun importBatch(events: List<MealSourceEvent>, traceId: TraceId): MealImportResult {
        val now = clock.nowUtcEpochMs()
        var skippedInvalid = 0
        var skippedFuture = 0
        val writes = mutableListOf<MealImportWrite>()
        for (event in events) {
            when (event) {
                is MealSourceEvent.Active -> when {
                    !isValidImportedMeal(event) -> skippedInvalid++
                    // Source clocks may run slightly ahead; more than 60 s is a bad event and is
                    // skipped without failing the batch (docs/specs/0004-diary.md).
                    event.eventTime.utcEpochMs > now + MAX_FUTURE_SKEW_MS -> skippedFuture++
                    else -> writes += MealImportWrite.Active(buildImportedMeal(event, now))
                }
                is MealSourceEvent.Deleted -> writes += MealImportWrite.Deleted(
                    source = event.source,
                    externalId = event.externalId,
                    sourceRevision = event.sourceRevision,
                    updatedAtMs = now,
                    deletedAtMs = now,
                )
            }
        }
        if (writes.isEmpty()) {
            return MealImportResult(
                written = 0,
                ignored = 0,
                skippedInvalid = skippedInvalid,
                skippedFuture = skippedFuture,
            )
        }
        val result = persist(traceId) { repository.importBatch(writes) }
        return MealImportResult(result.written, result.ignored, skippedInvalid, skippedFuture)
    }

    private fun isValidImportedMeal(event: MealSourceEvent.Active): Boolean =
        event.source != SourceId.MANUAL &&
            event.reportedCarbsGrams.isValidGrams() &&
            event.reportedProteinGrams.isValidGrams() &&
            event.reportedFatGrams.isValidGrams() &&
            (event.carbsSource == null || event.reportedCarbsGrams != null)

    private fun Double?.isValidGrams(): Boolean = this == null || (isFinite() && this >= 0.0)

    private fun buildImportedMeal(event: MealSourceEvent.Active, now: Long): MealReading = MealReading(
        id = idGenerator.nextId(),
        meal = MealRecord(
            text = event.text,
            components = emptyList(),
            reportedCarbsGrams = event.reportedCarbsGrams,
            reportedProteinGrams = event.reportedProteinGrams,
            reportedFatGrams = event.reportedFatGrams,
            carbsSource = event.carbsSource,
            analysis = event.analysis,
            source = event.source,
        ),
        eventTime = event.eventTime,
        externalId = event.externalId,
        updatedAtMs = now,
        sourceRevision = event.sourceRevision,
    )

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
                eventCode = MEAL_WRITE_FAILED,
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
        val MEAL_WRITE_FAILED = LogEventCode("diary.meal_write_failed")
    }
}
