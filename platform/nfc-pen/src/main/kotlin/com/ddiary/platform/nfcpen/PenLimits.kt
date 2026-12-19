package com.ddiary.platform.nfcpen

/** Session bounds and dose validity window (spec 0005 section 5 "Bounds"). */
internal object PenLimits {
    const val MAX_TURNS = 200
    const val MAX_SEGMENTS = 16
    const val MAX_ENTRIES = 1_000
    const val MAX_UNITS = 60.0
    const val MAX_AGE_MS = 365L * 24 * 60 * 60 * 1_000
}
