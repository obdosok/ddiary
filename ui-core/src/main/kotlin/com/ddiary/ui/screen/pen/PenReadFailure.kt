package com.ddiary.ui.screen.pen

/** Why a pen read failed, as the app shell reports it (docs/specs/ui/0009-nfc-pen-scan-flow.md section 2). */
enum class PenReadFailure {
    TAG_LOST,
    NOT_A_PEN,
    UNSUPPORTED,
    MALFORMED,
}
