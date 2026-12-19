package com.ddiary.diary

import com.ddiary.common.TraceId

/**
 * Undoes a pen import by deleting exactly the records it wrote as user deletions, so a later read
 * does not bring them back (docs/specs/0004-diary.md section 2; UI spec 0009).
 */
class UndoPenImportUseCase(private val deleteRecord: DeleteRecordUseCase) {
    suspend operator fun invoke(recordIds: List<String>, traceId: TraceId) {
        for (id in recordIds) {
            deleteRecord(RecordType.INSULIN, id, traceId)
        }
    }
}
