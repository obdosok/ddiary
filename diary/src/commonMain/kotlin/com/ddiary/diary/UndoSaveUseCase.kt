package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId

/**
 * Save "Undo": a new record is soft-deleted through [DeleteRecordUseCase], and an edited record is
 * written back with its previous editable values through the update path, stamped by [Clock] with
 * provenance unchanged (spec 3.6; docs/specs/0004-diary.md).
 */
class UndoSaveUseCase(
    private val deleteRecord: DeleteRecordUseCase,
    private val glucoseRepository: GlucoseRepository,
    private val insulinRepository: InsulinRepository,
    private val mealRepository: MealRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend fun undoNew(type: RecordType, id: String, traceId: TraceId): RecordActionResult =
        deleteRecord(type, id, traceId)

    suspend fun undoEdit(previous: GlucoseReading, traceId: TraceId): RecordActionResult {
        val restored = persistRecordWrite(traceId, clock, logger, RECORD_UNDO_FAILED) {
            if (glucoseRepository.findActiveById(previous.id) == null) {
                false
            } else {
                glucoseRepository.update(previous.copy(updatedAtMs = clock.nowUtcEpochMs()))
                true
            }
        }
        return if (restored) RecordActionResult.Done else RecordActionResult.NotFound
    }

    suspend fun undoEdit(previous: InsulinRecord, traceId: TraceId): RecordActionResult {
        val restored = persistRecordWrite(traceId, clock, logger, RECORD_UNDO_FAILED) {
            if (insulinRepository.findActiveById(previous.id) == null) {
                false
            } else {
                insulinRepository.update(previous.copy(updatedAtMs = clock.nowUtcEpochMs()))
                true
            }
        }
        return if (restored) RecordActionResult.Done else RecordActionResult.NotFound
    }

    suspend fun undoEdit(previous: MealReading, traceId: TraceId): RecordActionResult {
        val restored = persistRecordWrite(traceId, clock, logger, RECORD_UNDO_FAILED) {
            if (mealRepository.findActiveById(previous.id) == null) {
                false
            } else {
                mealRepository.update(previous.copy(updatedAtMs = clock.nowUtcEpochMs()))
            }
        }
        return if (restored) RecordActionResult.Done else RecordActionResult.NotFound
    }

    private companion object {
        val RECORD_UNDO_FAILED = LogEventCode("diary.record_undo_failed")
    }
}
