package com.ddiary.ui.screen.manualglucose

/** Typed inline validation result; the composable resolves the localized copy (docs/specs/0006-ui-core.md). */
enum class ManualGlucoseValidationError {
    REQUIRED,
    NOT_A_NUMBER,
    NOT_POSITIVE,
}
