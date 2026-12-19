package com.ddiary.ui.screen.settings

/** One remembered pen as its Settings row shows it; the serial is never shown beyond its last 4 characters. */
data class NfcPenRow(
    val serial: String,
    val model: String,
    val insulinId: String,
    val insulinName: String,
    val lastFour: String,
    val lastReadUtcMs: Long,
)
