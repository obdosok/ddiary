package com.ddiary.ui.screen.settings

import androidx.compose.runtime.Composable

/** The `full` "Range and alerts" row: its summary, whether a glucose alert is on, and its section content. */
data class SettingsRangeAlerts(
    val summary: String,
    val alertsOn: Boolean,
    val content: @Composable () -> Unit,
)
