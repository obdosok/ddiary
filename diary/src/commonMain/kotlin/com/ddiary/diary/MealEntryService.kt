package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealSourceEvent

/**
 * Sole meal write path for manual entry and automatic sources (ADR 0007; docs/specs/0004-diary.md).
 * Storage failures are logged redacted with the caller's `TraceId` (ADR 0008).
 */
class MealEntryService(
    private val repository: MealRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun log(input: MealEntryInput, traceId: TraceId): MealReading {
        validateComponents(input)
        validatePortionFactor(input.portionFactor)
        validateEventTime(input.eventTime)
        val reading = MealReading(
            id = idGenerator.nextId(),
            meal = MealRecord(
                text = input.text,
                components = input.components,
                source = SourceId.MANUAL,
                portionFactor = input.portionFactor,
                duration = input.duration,
            ),
            eventTime = input.eventTime,
            externalId = null,
            updatedAtMs = clock.nowUtcEpochMs(),
            photoFileRef = input.photoRef?.value,
        )
        persistRecordWrite(traceId, clock, logger, MEAL_WRITE_FAILED) {
            repository.insertManual(reading)
        }
        return reading
    }

    suspend fun edit(id: String, input: MealEntryInput, traceId: TraceId): MealReading {
        val existing = persistRecordWrite(traceId, clock, logger, MEAL_WRITE_FAILED) {
            repository.findActiveById(id)
        } ?: throw DomainError.NotFound()
        ensureEditable(existing)
        validateComponents(input)
        validatePortionFactor(input.portionFactor)
        validateEventTime(input.eventTime)
        val updated = existing.copy(
            meal = existing.meal.copy(
                text = input.text,
                components = input.components,
                portionFactor = input.portionFactor,
                duration = input.duration,
            ),
            eventTime = input.eventTime,
            updatedAtMs = clock.nowUtcEpochMs(),
            photoFileRef = when {
                input.removePhoto -> null
                else -> input.photoRef?.value ?: existing.photoFileRef
            },
        )
        val changed = persistRecordWrite(traceId, clock, logger, MEAL_WRITE_FAILED) {
            repository.update(updated)
        }
        if (!changed) {
            throw DomainError.NotFound()
        }
        return updated
    }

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
        val result = persistRecordWrite(traceId, clock, logger, MEAL_WRITE_FAILED) {
            repository.importBatch(writes)
        }
        return MealImportResult(result.written, result.ignored, skippedInvalid, skippedFuture)
    }

    private fun ensureEditable(existing: MealReading) {
        if (existing.meal.isImported) {
            throw DomainError.Validation(DomainError.Field.MEAL_SOURCE)
        }
    }

    private fun validateComponents(input: MealEntryInput) {
        // A title-only meal ("Save without parsing") has no components but needs its text (D182).
        if (input.components.isEmpty() && input.text.isBlank()) {
            throw DomainError.Validation(DomainError.Field.MEAL_COMPONENTS)
        }
    }

    private fun validatePortionFactor(factor: Double) {
        if (!factor.isFinite() || factor <= 0.0) {
            throw DomainError.Validation(DomainError.Field.PORTION_FACTOR)
        }
    }

    private fun validateEventTime(eventTime: EventTime) {
        if (eventTime.utcEpochMs > clock.nowUtcEpochMs()) {
            throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        }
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

    private companion object {
        const val MAX_FUTURE_SKEW_MS = 60_000L
        val MEAL_WRITE_FAILED = LogEventCode("diary.meal_write_failed")
    }
}
