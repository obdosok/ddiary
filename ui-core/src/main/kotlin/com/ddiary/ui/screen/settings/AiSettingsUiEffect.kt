package com.ddiary.ui.screen.settings

/** One-shot effects of the AI settings screen; navigation lives in each app shell. */
sealed interface AiSettingsUiEffect {
    data object NavigateBack : AiSettingsUiEffect
}
