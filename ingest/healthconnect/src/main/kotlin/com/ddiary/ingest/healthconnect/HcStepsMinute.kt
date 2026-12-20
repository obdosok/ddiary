package com.ddiary.ingest.healthconnect

/** One non-empty 1-minute bucket of the de-duplicated `StepsRecord.COUNT_TOTAL` aggregate. */
data class HcStepsMinute(val startMs: Long, val offsetSeconds: Int, val count: Long)
