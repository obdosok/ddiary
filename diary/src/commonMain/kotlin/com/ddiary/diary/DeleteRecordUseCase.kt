package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId

/**
 * Soft-deletes one glucose, insulin, or meal record by id, stamping `deleted_at_ms` from [Clock];
 * any source, including NFC pen, companion, and imported meals, is deleted the same way
 * (spec 4.3; T04.19; T04.10).
 */
class DeleteRecordUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(type: RecordType, id: String, traceId: TraceId): RecordActionResult {
        val deletedAtMs = clock.nowUtcEpochMs()
        val deleted = persistRecordWrite(traceId, clock, logger, RECORD_DELETE_FAILED) {
            when (type) {
                RecordType.GLUCOSE -> glucoseRepository.softDelete(id, deletedAtMs)
                RecordType.INSULIN -> insulinRepository.softDelete(id, deletedAtMs)
                RecordType.MEAL -> mealRepository.softDelete(id, deletedAtMs)
            }
        }
        return if (deleted) RecordActionResult.Done else RecordActionResult.NotFound
    }

    private companion object {
        val RECORD_DELETE_FAILED = LogEventCode("diary.record_delete_failed")
    }
}
