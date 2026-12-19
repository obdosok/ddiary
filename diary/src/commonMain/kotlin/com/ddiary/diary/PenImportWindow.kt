package com.ddiary.diary

/**
 * The first-read import window a user chooses for a newly remembered NFC pen: the last 7 days or
 * every dose in the pen's memory (spec 3.1.2; docs/specs/0004-diary.md section 2). Later reads
 * pass no window and import every dose not yet in the diary.
 */
enum class PenImportWindow {
    LAST_7_DAYS,
    ALL,
}
