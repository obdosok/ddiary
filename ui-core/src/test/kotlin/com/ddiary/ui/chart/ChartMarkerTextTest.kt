package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartMarkerTextTest {
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.UK, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.UK,
    )
    private val eventLabels = ChartEventLabels(
        bolus = "%1\$s bolus",
        basal = "%1\$s basal",
        doseUnit = "%1\$s U",
        carbsUnit = "%1\$s g",
        meal = "%1\$s · %2\$s",
        mealNoCarbs = "Carbs not set",
    )
    private val menuLabels = ChartMarkerMenuLabels(
        bolus = "Bolus %1\$s · %2\$s",
        basal = "Basal %1\$s · %2\$s",
        meal = "%1\$s · %2\$s",
        fingerstick = "Fingerstick %1\$s · %2\$s",
    )

    @Test
    fun formatsInsulinMenuLinesWithTheRecordTime() {
        assertEquals(
            "Bolus 4 U · 13:20",
            menuLine(eventTarget("bolus", ChartEventKind.BOLUS, InsulinUnits(4.0))),
        )
        assertEquals(
            "Basal 12.5 U · 13:20",
            menuLine(eventTarget("basal", ChartEventKind.BASAL, InsulinUnits(12.5))),
        )
    }

    @Test
    fun aMealWithoutCarbsHasNoMarkerLabelNeverZeroGrams() {
        val meal = ChartEvent(
            id = "meal",
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            kind = ChartEventKind.MEAL,
            carbsGrams = null,
            mealText = "Soup",
        )

        assertNull(chartMarkerLabel(meal, formatting, eventLabels))
    }

    @Test
    fun aComputedMealSumIsLabelledInWholeGrams() {
        val meal = ChartEvent(
            id = "meal",
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            kind = ChartEventKind.MEAL,
            carbsGrams = 27.059999999999995,
            mealText = "Lunch",
        )

        assertEquals("27 g", chartMarkerLabel(meal, formatting, eventLabels))
        assertEquals("Lunch · 27 g · 13:20", menuLine(target(meal)))
    }

    @Test
    fun formatsMealAndFingerstickMenuLinesWithTheRecordTime() {
        val meal = ChartEvent(
            id = "meal",
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            kind = ChartEventKind.MEAL,
            carbsGrams = 45.0,
            mealText = "Lunch",
        )
        assertEquals("Lunch · 45 g · 13:20", menuLine(target(meal)))
        val point = ChartPoint(
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            strand = "manual",
            isManual = true,
            id = "finger",
        )
        assertEquals(
            "Fingerstick 124\u00A0mg/dL · 13:20",
            chartMarkerMenuLine(
                ChartMarkerTarget.Fingerstick(point, 0f, 0f),
                formatting,
                eventLabels,
                menuLabels,
            ),
        )
    }

    @Test
    fun formatsMmolLFingerstickDescriptionAndMenuLine() {
        val mmolFormatting = formatting.copy(unit = DisplayUnit.MMOL_L)
        val point = ChartPoint(
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            strand = "manual",
            isManual = true,
            id = "finger",
        )
        assertEquals(
            "Fingerstick 6.9\u00A0mmol/L, 13:20",
            chartMarkerFingerstickDescription(point, mmolFormatting, "Fingerstick %1\$s, %2\$s"),
        )
        assertEquals(
            "Fingerstick 6.9\u00A0mmol/L · 13:20",
            chartMarkerMenuLine(
                ChartMarkerTarget.Fingerstick(point, 0f, 0f),
                mmolFormatting,
                eventLabels,
                menuLabels,
            ),
        )
    }

    @Test
    fun edgeLabelsHaveNoMenuLine() {
        val point = ChartPoint(
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(40.0),
            status = GlucosePlausibilityStatus.LO,
            strand = "local_companion",
            id = "lo",
        )
        val target = ChartMarkerTarget.Edge(
            ChartGeometry.EdgeMarker(point, x = 10f, y = 200f, edge = ChartGeometry.Edge.BOTTOM),
        )

        assertNull(chartMarkerMenuLine(target, formatting, eventLabels, menuLabels))
    }

    private fun menuLine(target: ChartMarkerTarget): String? =
        chartMarkerMenuLine(target, formatting, eventLabels, menuLabels)

    private fun eventTarget(id: String, kind: ChartEventKind, dose: InsulinUnits): ChartMarkerTarget {
        val event = ChartEvent(
            id = id,
            utcMs = utc(2026, 12, 15, 13, 20),
            offsetSeconds = 0,
            kind = kind,
            dose = dose,
        )
        return target(event)
    }

    private fun target(event: ChartEvent): ChartMarkerTarget = ChartMarkerTarget.Event(
        marker = ChartMarker(event = event, x = 0f, lane = chartMarkerLane(event.kind), label = null),
        x = 0f,
        y = 0f,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
}
