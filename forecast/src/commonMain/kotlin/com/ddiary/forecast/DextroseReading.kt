package com.ddiary.forecast

import com.ddiary.domain.glucose.GlucoseValue

/**
 * Newest standard-visible reading as the dextrose row sees it; a null [value] is a `LO` reading, which has no number
 * (UI spec 0014, D447).
 */
data class DextroseReading(val value: GlucoseValue?, val timeMs: Long)
