package com.ddiary.cgmdirect

/** The previous accepted scan of a sensor, used to bound the next image's sensor age. */
data class LastScan(val ageMinutes: Int, val captureTimeUtcMs: Long)
