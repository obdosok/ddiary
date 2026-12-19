package com.ddiary.diary

/**
 * A pen the user has already chosen an insulin for (docs/specs/0004-diary.md section 2): its NFC
 * serial and model, the catalog insulin id it dispenses, and when it was last read (UTC epoch ms).
 */
data class RememberedPen(
    val serial: String,
    val model: String,
    val insulinId: String,
    val lastReadUtcMs: Long,
)
