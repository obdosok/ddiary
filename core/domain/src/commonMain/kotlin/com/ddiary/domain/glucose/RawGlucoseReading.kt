package com.ddiary.domain.glucose

import com.ddiary.domain.SourceId

/** Unvalidated raw reading; accepts any Double unlike [GlucoseValue] (docs/specs/0001-core-domain.md). */
data class RawGlucoseReading(
    val mgDl: Double,
    val source: SourceId,
    val sourceFlag: GlucoseSourceFlag? = null,
)
