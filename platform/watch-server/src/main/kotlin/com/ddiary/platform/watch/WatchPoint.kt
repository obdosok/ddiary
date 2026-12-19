package com.ddiary.platform.watch

/** One drawn graph point: UTC epoch ms and a value already in the display unit. */
data class WatchPoint(val utcEpochMs: Long, val value: Double)
