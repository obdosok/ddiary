package com.ddiary.ingest.healthconnect

/** One heart-rate sample of a record; [timeMs] is UTC epoch milliseconds. */
data class HcHeartRateSample(val timeMs: Long, val beatsPerMinute: Long)
