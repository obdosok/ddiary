package com.ddiary.ui.screen.settings

/** App-supplied Settings values: the current app language and the About screen content. */
data class SettingsAppInfo(
    val language: SettingsLanguage?,
    val about: SettingsAbout,
)
