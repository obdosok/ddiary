package com.ddiary.diary

/** Kind of committed Level A data change; kinds only, never ids or values (docs/specs/0004-diary.md section 14). */
enum class DataChange {
    GLUCOSE,
    INSULIN,
    MEAL,
    SETTINGS,
}
