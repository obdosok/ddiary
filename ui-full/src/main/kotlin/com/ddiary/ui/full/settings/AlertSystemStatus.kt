package com.ddiary.ui.full.settings

/** What the system says about alerts; read by `:app-full` each time the screen resumes. */
data class AlertSystemStatus(
    val notificationsOff: Boolean = false,
    val backgroundUpdatesOff: Boolean = false,
    val dndAllowed: Boolean = false,
)
