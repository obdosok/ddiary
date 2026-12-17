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
import kotlin.test.assertTrue

class ChartMarkerHitTestTest {
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.ENGLISH,
    )
    private val start = utc(2026, 12, 15, 10, 0)
    private val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
    private val laneInsetPx = 18f

    @Test
    fun placesEventMarkersInTheirLanesAndFingerstickDiamondsAtTheirValue() {
        val fingerstickMs = start + 2 * HOUR_MS
        val point = point(fingerstickMs, 124.0, isManual = true, id = "finger-1")
        val geometry = geometry(listOf(point))
        val events = listOf(
            bolus(start + HOUR_MS, "bolus-1", 4.0),
            meal(start + 3 * HOUR_MS, "meal-1", "Lunch", 45.0),
        )

        val targets = chartMarkerTargets(events, geometry, laneInsetPx)

        assertEquals(3, targets.size)
        val bolus = targets[0] as ChartMarkerTarget.Event
        assertEquals(laneInsetPx, bolus.y)
        assertEquals(geometry.xFor(start + HOUR_MS), bolus.x)
        val meal = targets.single { it.key == "event:MEAL:meal-1" } as ChartMarkerTarget.Event
        assertEquals(200f - laneInsetPx, meal.y)
        val finger = targets.single { it.key.startsWith("fingerstick:") } as ChartMarkerTarget.Fingerstick
        assertEquals(geometry.xFor(fingerstickMs), finger.x)
        assertEquals(geometry.yFor(124.0), finger.y)
    }

    @Test
    fun aTapInsideThe48DpHalfExtentHitsAndJustOutsideMisses() {
        val geometry = geometry(emptyList())
        val target = chartMarkerTargets(listOf(bolus(start + HOUR_MS, "bolus-1", 4.0)), geometry, laneInsetPx).single()

        assertEquals(listOf(target), chartMarkerHits(listOf(target), target.x, target.y, HALF_EXTENT))
        assertEquals(
            listOf(target),
            chartMarkerHits(listOf(target), target.x + HALF_EXTENT, target.y + HALF_EXTENT, HALF_EXTENT),
        )
        assertTrue(
            chartMarkerHits(listOf(target), target.x + HALF_EXTENT + 0.1f, target.y, HALF_EXTENT).isEmpty(),
        )
        assertTrue(
            chartMarkerHits(listOf(target), target.x, target.y - HALF_EXTENT - 0.1f, HALF_EXTENT).isEmpty(),
        )
    }

    @Test
    fun overlappingMarkersAreAllReturnedInTimeAndIdOrder() {
        val geometry = geometry(emptyList())
        val events = listOf(
            bolus(start + HOUR_MS, "bolus-b", 6.0),
            bolus(start + HOUR_MS, "bolus-a", 4.0),
        )
        val targets = chartMarkerTargets(events, geometry, laneInsetPx)
        val hit = targets.first()

        val hits = chartMarkerHits(targets, hit.x, hit.y, HALF_EXTENT)

        assertEquals(listOf("bolus-a", "bolus-b"), hits.map { (it as ChartMarkerTarget.Event).marker.event.id })
    }

    @Test
    fun fingersticksAndEdgeLabelsAreHitTargets() {
        val lo = point(start + HOUR_MS, 40.0, status = GlucosePlausibilityStatus.LO, id = "lo-1")
        val finger = point(start + 2 * HOUR_MS, 124.0, isManual = true, id = "finger-1")
        val geometry = geometry(listOf(lo, finger))
        val targets = chartMarkerTargets(emptyList(), geometry, laneInsetPx)

        val edge = targets.single { it is ChartMarkerTarget.Edge }
        val fingerTarget = targets.single { it is ChartMarkerTarget.Fingerstick }

        assertEquals(listOf(edge), chartMarkerHits(targets, edge.x, geometry.size.height, HALF_EXTENT))
        assertEquals(
            listOf(fingerTarget),
            chartMarkerHits(targets, fingerTarget.x, fingerTarget.y, HALF_EXTENT),
        )
    }

    @Test
    fun noMarkerNearTheTapGivesAnEmptyHitList() {
        val geometry = geometry(emptyList())
        val events = listOf(meal(start + 5 * HOUR_MS, "meal-1", "Lunch", 45.0))
        val target = chartMarkerTargets(events, geometry, laneInsetPx).single()

        assertTrue(
            chartMarkerHits(listOf(target), target.x + 60f, target.y + 60f, HALF_EXTENT).isEmpty(),
        )
    }

    @Test
    fun recordRefsDistinguishInsulinAndFingerstickAndLeaveMealsAndEdgesWithoutOne() {
        val lo = point(start + 5 * HOUR_MS, 40.0, status = GlucosePlausibilityStatus.LO, id = "lo-1")
        val finger = point(start + 2 * HOUR_MS, 124.0, isManual = true, id = "finger-1")
        val geometry = geometry(listOf(lo, finger))
        val events = listOf(
            bolus(start + HOUR_MS, "bolus-1", 4.0),
            basal(start + 3 * HOUR_MS, "basal-1", 12.0),
            meal(start + 4 * HOUR_MS, "meal-1", "Lunch", 45.0),
        )
        val targets = chartMarkerTargets(events, geometry, laneInsetPx).associateBy { it.key }

        assertEquals(
            ChartRecordRef(ChartRecordKind.INSULIN, "bolus-1"),
            chartMarkerRecordRef(requireNotNull(targets["event:BOLUS:bolus-1"])),
        )
        assertEquals(
            ChartRecordRef(ChartRecordKind.INSULIN, "basal-1"),
            chartMarkerRecordRef(requireNotNull(targets["event:BASAL:basal-1"])),
        )
        assertEquals(
            ChartRecordRef(ChartRecordKind.FINGERSTICK, "finger-1"),
            chartMarkerRecordRef(requireNotNull(targets["fingerstick:finger-1:${start + 2 * HOUR_MS}"])),
        )
        val meal = requireNotNull(targets["event:MEAL:meal-1"])
        assertNull(chartMarkerRecordRef(meal))
        assertEquals("meal-1", chartMarkerMealEvent(meal)?.id)
        val edge = targets.values.single { it is ChartMarkerTarget.Edge }
        assertNull(chartMarkerRecordRef(edge))
        assertNull(chartMarkerMealEvent(edge))
    }

    private fun geometry(points: List<ChartPoint>): ChartGeometry = ChartGeometry(
        size = ChartSize(width = 300f, height = 200f),
        viewport = viewport,
        points = points,
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        isManual: Boolean = false,
        id: String = "",
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = if (isManual) "manual" else "local_companion",
        isManual = isManual,
        id = id,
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

    private fun meal(utcMs: Long, id: String, text: String, carbs: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.MEAL,
        carbsGrams = carbs,
        mealText = text,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val HALF_EXTENT = 24f
    }
}
