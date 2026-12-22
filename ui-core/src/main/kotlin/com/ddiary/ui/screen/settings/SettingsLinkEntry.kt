package com.ddiary.ui.screen.settings

/** A `full` start row that opens a screen of its own: its summary and what a tap does. */
data class SettingsLinkEntry(val summary: String, val onClick: () -> Unit)
