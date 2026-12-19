package com.ddiary.ui.screen.pen

/** The error texts of the Error state; storage failures and malformed reads share [GENERIC]. */
enum class PenSheetError {
    TAG_LOST,
    NOT_A_PEN,
    UNSUPPORTED,
    GENERIC,
}
