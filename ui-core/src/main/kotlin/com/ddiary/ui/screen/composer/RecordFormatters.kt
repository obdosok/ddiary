package com.ddiary.ui.screen.composer

import com.ddiary.diary.HistoryRecord
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

internal class RecordFormatters(val insulin: InsulinDoseFormatter, val meal: MealNumberFormatter)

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
    is HistoryRecord.Meal -> DeleteRecordPrompt.Meal(
        carbsText = meal.meal.carbsGrams?.let(formatters.meal::formatWhole),
        timeText = formatters.insulin.formatTime(meal.eventTime),
        source = meal.source,
    )
    is HistoryRecord.Activity -> null
}
