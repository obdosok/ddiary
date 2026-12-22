package com.ddiary.ui.screen.history

import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.PhotoRef
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.format.formatTemplate
import kotlin.math.roundToInt

/** Maps a meal onto its History row; carbs and kcal come from the record and are never recomputed (UI spec 0004). */
internal fun mapMealRow(record: HistoryRecord.Meal, display: HistoryDisplay): HistoryRowUi {
    val meal = record.meal
    val stored = meal.meal
    val title = stored.carbsGrams?.let { carbs ->
        formatTemplate(display.rowMealCarbsTemplate, display.gramsFormatter.format(carbs))
    } ?: display.rowCarbsNotSet
    val description = stored.text.ifBlank { stored.components.joinToString(", ") { it.name } }
    val factor = stored.portionFactor.takeIf { it != 1.0 }?.let { value ->
        formatTemplate(display.rowMealFactorTemplate, display.gramsFormatter.formatFactor(value))
    }
    val subtitleParts = listOfNotNull(
        listOfNotNull(description.ifBlank { null }, factor).joinToString(" ").ifBlank { null },
        stored.kcal?.let { formatTemplate(display.rowMealKcalTemplate, it.roundToInt().toString()) },
        if (stored.isImported) display.sourceCompanion else null,
    )
    return HistoryRowUi(
        id = meal.id,
        kind = TimelineRecordKind.MEAL,
        title = title,
        subtitle = subtitleParts.joinToString(display.subtitleSeparator),
        eventTimeText = display.insulinFormatter.formatTime(meal.eventTime),
        isOutOfRange = false,
        editable = true,
        photoRef = meal.photoRefs.firstNotNullOfOrNull(PhotoRef::parse),
    )
}
