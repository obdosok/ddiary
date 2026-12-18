package com.ddiary.ui.chart

import com.ddiary.ui.screen.composer.storedMeal
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartMarkersTest {
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.ENGLISH,
    )

    private val labels = ChartEventLabels(
        bolus = "%1\$s bolus",
        basal = "%1\$s basal",
        doseUnit = "%1\$s U",
        carbsUnit = "%1\$s g",
        meal = "%1\$s · %2\$s",
        mealNoCarbs = "Carbs not set",
    )

    private val labelWidths = mapOf(
        "4 U" to 24f,
        "6 U" to 24f,
        "8 U" to 24f,
        "10 U" to 28f,
        "12.5 U" to 40f,
        "45 g" to 28f,
    )

    @Test
    fun laysOutEventsInTheirLanesWithLabelTextInTimeOrder() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val events = listOf(
            meal(start + 3 * HOUR_MS, "meal", "Lunch", 45.0),
            bolus(start + HOUR_MS, "bolus", 4.0),
            meal(start + 4 * HOUR_MS, "meal-no-carbs", "Dinner", null),
            basal(start + 2 * HOUR_MS, "basal", 12.5),
            bolus(start + 7 * HOUR_MS, "outside", 2.0),
        )

        val markers = ChartMarkers(
            geometry = geometry(viewport),
            events = events,
            formatting = formatting,
            labels = labels,
            labelWidthsPx = labelWidths,
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers

        assertEquals(listOf("bolus", "basal", "meal", "meal-no-carbs"), markers.map { it.event.id })
        assertEquals(
            listOf(
                ChartMarkerLane.TOP,
                ChartMarkerLane.TOP,
                ChartMarkerLane.BOTTOM,
                ChartMarkerLane.BOTTOM,
            ),
            markers.map { it.lane },
        )
        assertEquals(50f, markers[0].x)
        assertEquals(150f, markers[2].x)
        assertEquals(listOf("4 U", "12.5 U", "45 g", null), markers.map { it.label })
    }

    @Test
    fun hidesLabelsBeyondTwentyFourHoursButKeepsTheMarkers() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.THREE_DAYS.millis)
        val events = listOf(
            bolus(start + HOUR_MS, "bolus", 4.0),
            meal(start + 2 * HOUR_MS, "meal", "Lunch", 45.0),
        )

        val markers = ChartMarkers(
            geometry = geometry(viewport),
            events = events,
            formatting = formatting,
            labels = labels,
            labelWidthsPx = labelWidths,
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers

        assertEquals(2, markers.size)
        assertEquals(listOf<String?>(null, null), markers.map { it.label })
    }

    @Test
    fun thinsCollidingLabelsPerLaneWithoutDroppingMarkers() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val events = listOf(
            bolus(start + HOUR_MS, "bolus-1", 4.0),
            bolus(start + HOUR_MS, "bolus-2", 6.0),
            basal(start + HOUR_MS + 10 * MINUTE_MS, "basal-close", 8.0),
            meal(start + HOUR_MS, "meal", "Lunch", 45.0),
            basal(start + 3 * HOUR_MS, "basal-far", 10.0),
        )

        val markers = ChartMarkers(
            geometry = geometry(viewport),
            events = events,
            formatting = formatting,
            labels = labels,
            labelWidthsPx = labelWidths,
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers

        assertEquals(5, markers.size)
        assertEquals(
            mapOf(
                "bolus-1" to "4 U",
                "bolus-2" to null,
                "basal-close" to null,
                "meal" to "45 g",
                "basal-far" to "10 U",
            ),
            markers.associate { it.event.id to it.label },
        )
    }

    @Test
    fun thinsNeighbouringLabelsWhenMeasuredWidthsGrowAtLargeFontScale() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val events = listOf(
            bolus(start + HOUR_MS, "bolus-1", 4.0),
            bolus(start + HOUR_MS + 36 * MINUTE_MS, "bolus-2", 6.0),
        )
        val geometry = geometry(viewport)

        val normal = ChartMarkers(
            geometry = geometry,
            events = events,
            formatting = formatting,
            labels = labels,
            labelWidthsPx = mapOf("4 U" to 24f, "6 U" to 24f),
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers
        val largeFontScale = ChartMarkers(
            geometry = geometry,
            events = events,
            formatting = formatting,
            labels = labels,
            labelWidthsPx = mapOf("4 U" to 72f, "6 U" to 72f),
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers

        assertEquals(listOf<String?>("4 U", "6 U"), normal.map { it.label })
        assertEquals(2, largeFontScale.size)
        assertEquals(listOf<String?>("4 U", null), largeFontScale.map { it.label })
    }

    @Test
    fun mealWithoutCarbsHasNoMarkerLabel() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val marker = ChartMarkers(
            geometry = geometry(viewport),
            events = listOf(meal(start + HOUR_MS, "meal", "Soup", null)),
            formatting = formatting,
            labels = labels,
            labelWidthsPx = labelWidths,
            labelPaddingPx = MARKER_LABEL_PADDING_PX,
        ).markers.single()

        assertNull(marker.label)
    }

    private fun geometry(viewport: ChartViewport): ChartGeometry = ChartGeometry(
        size = ChartSize(width = 300f, height = 200f),
        viewport = viewport,
        points = emptyList(),
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )

    private fun bolus(utcMs: Long, id: String, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BOLUS,
        dose = InsulinUnits(dose),
    )

    private fun basal(utcMs: Long, id: String, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BASAL,
        dose = InsulinUnits(dose),
    )

    @Test
    fun aManualTitleOnlyMealIsAMarkerWithoutCarbs() {
        val reading = storedMeal(text = "beet soup", components = emptyList())

        val event = ChartEvent.from(reading)

        assertNull(event.carbsGrams)
        assertEquals("beet soup", event.mealText)
    }

    private fun meal(
        utcMs: Long,
        id: String,
        text: String,
        carbsGrams: Double?,
    ): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.MEAL,
        carbsGrams = carbsGrams,
        mealText = text,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val MINUTE_MS = 60_000L
        const val MARKER_LABEL_PADDING_PX = 4f
    }
}
