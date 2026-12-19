package com.ddiary.ui.screen.settings

/** One entry with its position in the read list (it identifies the expanded row) and its local UTC offset. */
data class ErrorLogRow(val index: Int, val record: ErrorLogEntry, val utcOffsetSeconds: Int)
