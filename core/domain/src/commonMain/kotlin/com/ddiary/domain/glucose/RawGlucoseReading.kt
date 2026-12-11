package com.ddiary.domain.glucose

/** Unvalidated raw reading; accepts any Double unlike [GlucoseValue] (docs/specs/0001-core-domain.md). */
data class RawGlucoseReading(
    val mgDl: Double,
    val sourceFlag: GlucoseSourceFlag? = null,
)
