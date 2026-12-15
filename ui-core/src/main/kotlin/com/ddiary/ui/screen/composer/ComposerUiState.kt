package com.ddiary.ui.screen.composer

/** Immutable composer sheet state (docs/specs/ui/0013-home-and-app-shell.md). */
data class ComposerUiState(
    val isOpen: Boolean,
    val selectedTab: ComposerTab,
    val time: TimeChipState,
    val glucose: GlucoseFormUiState,
    val insulin: InsulinFormUiState,
    val discardDialogVisible: Boolean,
)
