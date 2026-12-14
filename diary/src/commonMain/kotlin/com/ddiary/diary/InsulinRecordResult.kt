package com.ddiary.diary

/**
 * Outcome of [InsulinEntryService.record]: either the saved dose or the existing manual/NFC dose
 * that blocks an unconfirmed new manual entry (docs/spec 3.1.4; docs/specs/0004-diary.md).
 */
sealed interface InsulinRecordResult {
    data class Saved(val record: InsulinRecord) : InsulinRecordResult

    data class PossibleDuplicate(val existing: InsulinRecord) : InsulinRecordResult
}
