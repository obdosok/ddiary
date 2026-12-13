package com.ddiary.ui.format

import com.ddiary.domain.glucose.GlucoseValue

/** UI-owned text parsing result for a glucose field (docs/specs/0006-ui-core.md). */
sealed interface GlucoseInputParseResult {
    data object Empty : GlucoseInputParseResult

    data object NotANumber : GlucoseInputParseResult

    data object NotPositive : GlucoseInputParseResult

    data class Valid(val value: GlucoseValue) : GlucoseInputParseResult
}
