package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId

/**
 * Clears `deleted_at_ms` on one soft-deleted glucose, insulin, or meal record for the delete
 * "Undo"; restoring an already active record is a no-op, and NFC pen, companion, and imported
 * meal rows restore the same way (spec 4.3; D135; T04.19; T04.10).
 */
class RestoreRecordUseCase(
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(type: RecordType, id: String, traceId: TraceId): RecordActionResult {
        val active = persistRecordWrite(traceId, clock, logger, RECORD_RESTORE_FAILED) {
            when (type) {
                RecordType.GLUCOSE -> glucoseRepository.findActiveById(id) != null
                RecordType.INSULIN -> insulinRepository.findActiveById(id) != null
                RecordType.MEAL -> mealRepository.findActiveById(id) != null
            }
        }
        if (active) return RecordActionResult.Done
        val restored = persistRecordWrite(traceId, clock, logger, RECORD_RESTORE_FAILED) {
            when (type) {
                RecordType.GLUCOSE -> glucoseRepository.restore(id)
                RecordType.INSULIN -> insulinRepository.restore(id)
                RecordType.MEAL -> mealRepository.restore(id)
            }
        }
        return if (restored) RecordActionResult.Done else RecordActionResult.NotFound
    }

    private companion object {
        val RECORD_RESTORE_FAILED = LogEventCode("diary.record_restore_failed")
    }
}
