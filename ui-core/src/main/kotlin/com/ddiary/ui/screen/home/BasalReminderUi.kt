package com.ddiary.ui.screen.home

import com.ddiary.domain.insulin.InsulinUnits

/**
 * Display model of the Home basal reminder card (docs/specs/ui/0005-settings-and-basal-reminder.md).
 * [standardDose] is the user's scheduled dose, never computed or adjusted.
 */
data class BasalReminderUi(
    val insulinId: String,
    val standardDose: InsulinUnits,
    val insulinName: String,
    val doseText: String,
    val dosePluralCount: Int,
    val age: HomeAge,
    val isOverdue: Boolean,
    val titleText: String,
    val lineText: String,
)
