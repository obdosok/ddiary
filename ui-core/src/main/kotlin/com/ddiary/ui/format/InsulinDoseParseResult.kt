package com.ddiary.ui.format

import com.ddiary.domain.insulin.InsulinUnits

/** UI-owned text parsing result for an insulin dose field (docs/specs/ui/0002-manual-insulin-logging.md). */
sealed interface InsulinDoseParseResult {
    data object Empty : InsulinDoseParseResult

    data object NotANumber : InsulinDoseParseResult

    data object NotPositive : InsulinDoseParseResult

    data class Valid(val units: InsulinUnits) : InsulinDoseParseResult
}
