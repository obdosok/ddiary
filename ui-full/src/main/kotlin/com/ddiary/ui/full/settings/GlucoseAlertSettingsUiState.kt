package com.ddiary.ui.full.settings

import com.ddiary.insights.AlertSettings
import com.ddiary.insights.TargetRange

/** Immutable state of the glucose alert settings screen (UI spec 0017 sections 2 and 3). */
data class GlucoseAlertSettingsUiState(
    val settings: AlertSettings = AlertSettings(),
    val range: TargetRange = TargetRange.DEFAULT,
    val picker: AlertPicker? = null,
    val saveFailed: Boolean = false,
)
