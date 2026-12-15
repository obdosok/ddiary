package com.ddiary.ui.screen.composer

/** Inline validation errors of the Insulin form (docs/specs/ui/0002-manual-insulin-logging.md). */
enum class InsulinValidationError {
    REQUIRED,
    NOT_A_NUMBER,
    NOT_POSITIVE,
    CHOOSE_INSULIN,
}
