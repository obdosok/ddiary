package com.ddiary.ui.screen.settings

/** One-shot request for the screen host. */
sealed interface BackgroundUiEffect {
    data object RequestNotificationPermission : BackgroundUiEffect
}
