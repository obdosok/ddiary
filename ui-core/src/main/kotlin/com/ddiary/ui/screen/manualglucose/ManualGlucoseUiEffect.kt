package com.ddiary.ui.screen.manualglucose

/** One-shot screen effect; it is delivered through a channel so it never replays (docs/specs/0006-ui-core.md). */
sealed interface ManualGlucoseUiEffect {
    data object Saved : ManualGlucoseUiEffect
}
