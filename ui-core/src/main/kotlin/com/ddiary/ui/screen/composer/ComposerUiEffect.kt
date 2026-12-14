package com.ddiary.ui.screen.composer

/** One-shot composer effect; the host shows the "Saved" snackbar (docs/specs/ui/0013-home-and-app-shell.md). */
sealed interface ComposerUiEffect {
    data object Saved : ComposerUiEffect
}
