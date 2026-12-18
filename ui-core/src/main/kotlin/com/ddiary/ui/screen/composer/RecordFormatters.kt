package com.ddiary.ui.screen.composer

import com.ddiary.diary.HistoryRecord
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

internal class RecordFormatters(val insulin: InsulinDoseFormatter, val meal: MealNumberFormatter)

// An imported meal opens read-only elsewhere (T04.24 part B); it never reaches this editor, so no prompt.
internal fun HistoryRecord.toDeletePrompt(
    time: ManualGlucoseDisplay,
    formatters: RecordFormatters,
): DeleteRecordPrompt? = when (this) {
    is HistoryRecord.Glucose -> DeleteRecordPrompt.Glucose(
        valueText = time.formatter.format(reading.value, time.unit),
        timeText = formatters.insulin.formatTime(reading.eventTime),
        source = reading.source,
    )
    is HistoryRecord.Insulin -> DeleteRecordPrompt.Insulin(
        category = record.category,
        doseText = formatters.insulin.formatDose(record.dose),
        timeText = formatters.insulin.formatTime(record.eventTime),
        source = record.source,
    )
    is HistoryRecord.Meal -> if (meal.meal.isImported) {
        null
    } else {
        DeleteRecordPrompt.Meal(
            carbsText = formatters.meal.formatWhole(meal.meal.carbsGrams ?: 0.0),
            timeText = formatters.insulin.formatTime(meal.eventTime),
            source = meal.source,
        )
    }
}
