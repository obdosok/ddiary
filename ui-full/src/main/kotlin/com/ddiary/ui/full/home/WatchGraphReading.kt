package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/** One reading for the feed graph; the caller leaves out `IMPLAUSIBLE` ones. */
data class WatchGraphReading(val utcEpochMs: Long, val value: GlucoseValue, val status: GlucosePlausibilityStatus)
