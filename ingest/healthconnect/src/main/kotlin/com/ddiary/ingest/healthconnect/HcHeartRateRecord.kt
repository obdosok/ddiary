package com.ddiary.ingest.healthconnect

/** A `HeartRateRecord`: its samples plus the record's zone offset and origin package. */
data class HcHeartRateRecord(
    val origin: String,
    val offsetSeconds: Int,
    val samples: List<HcHeartRateSample>,
)
