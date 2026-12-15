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
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sole insulin write path for manual entry and automatic sources, so validation, provenance and
 * the duplicate check cannot diverge between them (ADR 0007; docs/specs/0004-diary.md). Storage
 * failures are logged redacted with the caller's `TraceId` (ADR 0008).
 */
class InsulinEntryService(
    private val repository: InsulinRepository,
    private val catalogRepository: InsulinCatalogRepository,
    private val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    suspend fun record(input: InsulinInput, traceId: TraceId): InsulinRecordResult {
        val dose = validatedDose(input.doseUnits, input.eventTime)
        validateSite(input.injectionSite, input.injectionSide)
        // A new manual record is never an air shot; only the editor toggles the flag (UI spec 0002).
        if (input.source == SourceId.MANUAL && input.isAirShot) {
            throw DomainError.Validation(DomainError.Field.AIR_SHOT)
        }
        val catalogEntry = catalogEntry(catalogRepository.observeEntries().first(), input.insulinId)
        val category = catalogEntry.category
        if (input.source == SourceId.MANUAL && !input.duplicateConfirmed) {
            val duplicate = persist(traceId) {
                repository.findDuplicateInWindow(
                    category = category,
                    dose = dose,
                    fromUtcEpochMs = input.eventTime.utcEpochMs - DUPLICATE_WINDOW_MS,
                    toUtcEpochMs = input.eventTime.utcEpochMs + DUPLICATE_WINDOW_MS,
                    anchorUtcEpochMs = input.eventTime.utcEpochMs,
                )
            }
            if (duplicate != null) return InsulinRecordResult.PossibleDuplicate(duplicate)
        }
        val record = InsulinRecord(
            id = idGenerator.nextId(),
            insulinId = input.insulinId,
            category = category,
            dose = dose,
            eventTime = input.eventTime,
            injectionSite = input.injectionSite,
            injectionSide = input.injectionSide,
            isAirShot = input.isAirShot,
            source = input.source,
            externalId = input.externalId,
            updatedAtMs = clock.nowUtcEpochMs(),
        )
        persist(traceId) { repository.save(record) }
        return InsulinRecordResult.Saved(record)
    }

    suspend fun importBatch(events: List<InsulinSourceEvent>, traceId: TraceId): InsulinImportResult {
        val builder = InsulinImportBuilder(idGenerator)
        val built = builder.build(
            events = events,
            now = clock.nowUtcEpochMs(),
            catalogEntries = { persist(traceId) { catalogRepository.observeEntries().first() } },
            resolveDefaultInsulin = { category -> persist(traceId) { resolveDefaultInsulin(category) } },
        )
        if (built.writes.isEmpty()) {
            return InsulinImportResult(
                written = 0,
                ignored = 0,
                skipped = built.skipped,
                unmatchedProduct = built.unmatchedProduct,
            )
        }
        val result = persist(traceId) { repository.importBatch(built.writes) }
        return InsulinImportResult(
            written = result.written,
            ignored = result.ignored,
            skipped = built.skipped,
            unmatchedProduct = built.unmatchedProduct,
        )
    }

    suspend fun edit(id: String, input: InsulinEdit, traceId: TraceId): InsulinRecord {
        val existing = persist(traceId) { repository.findActiveById(id) } ?: throw DomainError.NotFound()
        val dose = validatedDose(input.doseUnits, input.eventTime)
        validateSite(input.injectionSite, input.injectionSide)
        val catalogEntry = catalogEntry(catalogRepository.observeEntries().first(), input.insulinId)
        // The editor's type tabs are disabled, so an edit keeps the record's category (UI spec 0004).
        if (catalogEntry.category != existing.category) {
            throw DomainError.Validation(DomainError.Field.INSULIN_ID)
        }
        val updated = existing.copy(
            insulinId = input.insulinId,
            category = catalogEntry.category,
            dose = dose,
            eventTime = input.eventTime,
            injectionSite = input.injectionSite,
            injectionSide = input.injectionSide,
            isAirShot = input.isAirShot,
            updatedAtMs = clock.nowUtcEpochMs(),
        )
        persist(traceId) { repository.update(updated) }
        return updated
    }

    private fun validatedDose(doseUnits: Double, eventTime: EventTime): InsulinUnits {
        if (!doseUnits.isFinite() || doseUnits <= 0.0) {
            throw DomainError.Validation(DomainError.Field.INSULIN_UNITS)
        }
        if (eventTime.utcEpochMs > clock.nowUtcEpochMs()) {
            throw DomainError.Validation(DomainError.Field.EVENT_TIME)
        }
        return InsulinUnits(doseUnits)
    }

    private fun validateSite(site: InjectionSite?, side: InjectionSide?) {
        if (side != null && site == null) {
            throw DomainError.Validation(DomainError.Field.INJECTION_SIDE)
        }
    }

    private fun catalogEntry(entries: List<InsulinCatalogEntry>, insulinId: String): InsulinCatalogEntry =
        entries.firstOrNull { it.id == insulinId }
            ?: throw DomainError.Validation(DomainError.Field.INSULIN_ID)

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
                eventCode = INSULIN_WRITE_FAILED,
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
        const val DUPLICATE_WINDOW_MS = 45L * 60L * 1_000L
        val INSULIN_WRITE_FAILED = LogEventCode("diary.insulin_write_failed")
    }
}
