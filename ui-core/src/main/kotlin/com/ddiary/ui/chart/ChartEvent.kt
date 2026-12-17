package com.ddiary.ui.chart

import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits

/**
 * Renderable chart event with its own offset: insulin doses and meals shown as markers and in the
 * readout. Fingersticks travel as manual [ChartPoint]s; air shots are never mapped here.
 */
data class ChartEvent(
    val id: String,
    val utcMs: Long,
    val offsetSeconds: Int,
    val kind: ChartEventKind,
    val dose: InsulinUnits? = null,
    val carbsGrams: Double? = null,
    val mealText: String? = null,
) {
    companion object {
        fun from(record: InsulinRecord): ChartEvent = ChartEvent(
            id = record.id,
            utcMs = record.eventTime.utcEpochMs,
            offsetSeconds = record.eventTime.utcOffsetSeconds,
            kind = when (record.category) {
                InsulinCategory.BOLUS -> ChartEventKind.BOLUS
                InsulinCategory.BASAL -> ChartEventKind.BASAL
            },
            dose = record.dose,
        )

        fun from(record: MealReading): ChartEvent = ChartEvent(
            id = record.id,
            utcMs = record.eventTime.utcEpochMs,
            offsetSeconds = record.eventTime.utcOffsetSeconds,
            kind = ChartEventKind.MEAL,
            carbsGrams = record.meal.carbsGrams,
            mealText = record.meal.text,
        )
    }
}
