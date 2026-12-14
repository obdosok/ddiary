package com.ddiary.ui.screen.home

/** Latest manual reading rendered in the Home header (docs/specs/ui/0013-home-and-app-shell.md). */
data class HomeHeaderReading(
    val valueText: String,
    val unitText: String,
    val age: HomeAge,
    val isOutOfRange: Boolean,
)
