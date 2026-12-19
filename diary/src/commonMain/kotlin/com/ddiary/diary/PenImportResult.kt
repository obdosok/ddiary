package com.ddiary.diary

/**
 * Outcome of importing one NFC pen scan (docs/specs/0004-diary.md section 2): an unknown serial
 * returns [NewPen] without writing; a remembered pen returns [Imported] with the records the batch
 * actually wrote, the readings skipped because a dose of another source is already in the diary
 * (in reading time order), the readings the repository ignored (repeats and user-deleted pen
 * doses), and the invalid, future, or outside-window readings that were skipped.
 */
sealed interface PenImportResult {
    data class NewPen(val model: String, val serial: String, val doseCount: Int) : PenImportResult

    data class Imported(
        val newRecords: List<InsulinRecord>,
        val alreadyInDiary: List<PenAlreadyInDiary>,
        val ignored: Int,
        val skipped: Int,
    ) : PenImportResult
}
