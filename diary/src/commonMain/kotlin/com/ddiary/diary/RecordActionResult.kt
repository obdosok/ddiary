package com.ddiary.diary

/** Outcome of a delete, restore, or undo action when the addressed record does not exist (T04.19). */
sealed interface RecordActionResult {
    data object Done : RecordActionResult

    data object NotFound : RecordActionResult
}
