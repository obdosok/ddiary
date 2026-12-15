package com.ddiary.ui.screen.composer

/**
 * One-shot composer effect; the host shows the "Saved" or "Record deleted" snackbar with "Undo"
 * (docs/specs/ui/0013-home-and-app-shell.md; docs/specs/ui/0004-history-and-edit.md).
 */
sealed interface ComposerUiEffect {
    data object Saved : ComposerUiEffect

    data object Deleted : ComposerUiEffect
}
