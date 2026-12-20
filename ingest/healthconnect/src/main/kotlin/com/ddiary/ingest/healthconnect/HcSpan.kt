package com.ddiary.ingest.healthconnect

/** Time span of an upserted heart-rate or steps record, in UTC epoch milliseconds. */
data class HcSpan(val startMs: Long, val endMs: Long)
