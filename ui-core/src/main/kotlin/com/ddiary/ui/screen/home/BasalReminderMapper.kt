package com.ddiary.ui.screen.home

import com.ddiary.diary.BasalReminder
import com.ddiary.domain.insulin.InsulinCatalogEntry

internal fun mapBasalReminder(
    reminder: BasalReminder?,
    catalog: List<InsulinCatalogEntry>,
    nowUtcEpochMs: Long,
    display: HomeDisplay,
): BasalReminderUi? {
    if (reminder == null) return null
    val scheduledMs = reminder.scheduledAt.utcEpochMs
    val insulinName = catalog.firstOrNull { it.id == reminder.insulinId }?.name ?: reminder.insulinId
    val doseText = formatTemplate(
        display.insulinUnitTemplate,
        display.insulinFormatter.formatDose(reminder.standardDose),
    )
    val isOverdue = nowUtcEpochMs > scheduledMs
    val age = if (isOverdue) {
        ageBetweenUtcMs(scheduledMs, nowUtcEpochMs)
    } else {
        ageBetweenUtcMs(nowUtcEpochMs, scheduledMs)
    }
    val ageText = formatAge(
        age = age,
        minutesTemplate = display.ageMinutesTemplate,
        hoursTemplate = display.ageHoursTemplate,
        hoursMinutesTemplate = display.ageHoursMinutesTemplate,
    )
    val titleText = formatTemplate(
        display.basalCardTitleTemplate,
        display.insulinFormatter.formatTime(reminder.scheduledAt),
    )
    val lineText = formatTemplate(
        if (isOverdue) display.basalCardOverdueTemplate else display.basalCardDueInTemplate,
        insulinName,
        doseText,
        ageText,
    )
    return BasalReminderUi(
        insulinId = reminder.insulinId,
        standardDose = reminder.standardDose,
        titleText = titleText,
        lineText = lineText,
    )
}
