package com.ddiary.ui.screen.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable

/**
 * App-supplied Settings values and slots: the current app language, the About screen content and the
 * `full` entries `:ui-full` supplies (docs/specs/0006-ui-core.md; UI specs 0005 and 0014 section 2).
 * [dataSourceRows] is the direct sensor row and [calibrationRows] the calibration row of the "Glucose"
 * group; [extraSourceNames] are the `full` sources in use, for the Data sources summary. [startScroll]
 * is the start screen's scroll state hoisted by the shell, so it survives a section being open.
 * [foodAiRows] are the `full` rows below the AI row: with them "Food and AI" opens a section, else the AI screen.
 */
data class SettingsAppInfo(
    val language: SettingsLanguage?,
    val about: SettingsAbout,
    val rangeAlerts: SettingsRangeAlerts? = null,
    val forecastModel: SettingsLinkEntry? = null,
    val dataSourceRows: (@Composable () -> Unit)? = null,
    val calibrationRows: (@Composable () -> Unit)? = null,
    val extraSourceNames: List<String> = emptyList(),
    val startScroll: ScrollState? = null,
    val foodAiRows: (@Composable () -> Unit)? = null,
)
