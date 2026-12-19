package com.ddiary.ui.screen.settings

import com.ddiary.common.LogRecord

/** One record with its position in the read list (it identifies the expanded row) and its local UTC offset. */
data class ErrorLogRow(val index: Int, val record: LogRecord, val utcOffsetSeconds: Int)
