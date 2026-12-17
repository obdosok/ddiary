package com.ddiary.ui.chart

import androidx.compose.ui.graphics.Color
import com.ddiary.diary.ChartWindow
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.extension.ChartLineStyle
import com.ddiary.ui.screen.chart.chartEvents
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChartMinimapGeometryTest {
    @Test
    fun marksPlaceMealsAndInsulinDosesAtTheirTimeInsideTheLoadedRange() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS
        val events = listOf(
            ChartEvent("bolus", loadedFrom + DAY_MS, 0, ChartEventKind.BOLUS, dose = InsulinUnits(4.0)),
            ChartEvent("meal", loadedFrom + 2 * DAY_MS, 0, ChartEventKind.MEAL, mealText = "Lunch"),
            ChartEvent("basal", loadedFrom + 2 * DAY_MS + 12 * HOUR_MS, 0, ChartEventKind.BASAL),
            ChartEvent("old", loadedFrom - HOUR_MS, 0, ChartEventKind.BOLUS),
            ChartEvent("future", loadedTo + HOUR_MS, 0, ChartEventKind.MEAL),
        )

        val marks = chartMinimapMarks(events, loadedFrom, loadedTo)

        assertEquals(listOf(ChartEventKind.BOLUS, ChartEventKind.MEAL, ChartEventKind.BASAL), marks.map { it.kind })
        assertEquals(1f / 3f, marks[0].xFraction, 0.0001f)
        assertEquals(2f / 3f, marks[1].xFraction, 0.0001f)
        assertEquals((2f * DAY_MS + 12 * HOUR_MS) / (3f * DAY_MS), marks[2].xFraction, 0.0001f)
    }

    @Test
    fun airShotsNeverGetAMinimapMark() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS
        val bolus = insulinRecord("bolus", loadedFrom + DAY_MS, isAirShot = false)
        val airShot = insulinRecord("air-shot", loadedFrom + DAY_MS + HOUR_MS, isAirShot = true)
        val events = chartEvents(
            window = ChartWindow(readings = emptyList(), doses = listOf(bolus, airShot)),
            fromUtcMs = loadedFrom,
            toUtcMsInclusive = loadedTo,
        )

        val marks = chartMinimapMarks(events, loadedFrom, loadedTo)

        assertEquals(events.size, marks.size)
        assertEquals(1, marks.size)
        assertEquals(1f / 3f, marks.single().xFraction, 0.0001f)
    }

    @Test
    fun midnightsUseTheLocalOffsetAndMapToTheirStripPositions() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS
        val offsetSecondsAt: (Long) -> Int = { 3_600 }

        val midnights = chartMinimapMidnights(loadedFrom, loadedTo, offsetSecondsAt)

        assertEquals(
            listOf(
                utc(2026, 12, 12, 23, 0),
                utc(2026, 12, 13, 23, 0),
                utc(2026, 12, 14, 23, 0),
            ),
            midnights,
        )
        val first = midnights.first()
        assertEquals(
            (first - loadedFrom).toFloat() / (loadedTo - loadedFrom),
            chartMinimapFraction(first, loadedFrom, loadedTo),
            0.0001f,
        )
        assertEquals(7f / 72f, chartMinimapFraction(first, loadedFrom, loadedTo), 0.0001f)
        assertEquals(
            "13 December",
            chartMinimapDateLabel(first, offsetSecondsAt, Locale.ENGLISH),
        )
    }

    @Test
    fun dragDistanceConvertsToTheTimeTheFingerCoveredOnTheMinimap() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS

        assertEquals(DAY_MS, chartMinimapDragDeltaMs(100f, 300f, loadedFrom, loadedTo))
        assertEquals(-DAY_MS, chartMinimapDragDeltaMs(-100f, 300f, loadedFrom, loadedTo))
        assertEquals(0L, chartMinimapDragDeltaMs(100f, 0f, loadedFrom, loadedTo))
    }

    @Test
    fun theMinimapLineUsesTheLineStyleSlotAndStaysNeutralByDefault() {
        val point = point(utc(2026, 12, 13, 12, 0), 120.0)
        val styled = ChartLineStyle(color = Color.Red, widthScale = 1.3f)

        val custom = chartMinimapSegmentStyle(point, { styled }, Color.Blue)
        val neutral = chartMinimapSegmentStyle(point, null, Color.Blue)

        assertEquals(Color.Red, custom.color)
        assertEquals(1.3f, custom.widthScale, 0.0001f)
        assertEquals(Color.Blue, neutral.color)
        assertEquals(1f, neutral.widthScale, 0.0001f)
    }

    @Test
    fun theFrameGrabAreaIsAtLeastTheMinimumTouchTargetAndRejectsPointsOutsideIt() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS
        val viewport = ChartViewport(loadedFrom + 30 * HOUR_MS, loadedFrom + 36 * HOUR_MS)
        val range = ChartLoadedRange(loadedFrom, loadedTo)
        val width = 300f
        val grab = 48f

        val frameCenter = (30f + 3f) / 72f * width
        assertTrue(
            chartMinimapFrameHit(
                pointerX = frameCenter + grab / 2f - 1f,
                widthPx = width,
                viewport = viewport,
                loadedRange = range,
                minGrabWidthPx = grab,
            ),
        )
        assertTrue(
            chartMinimapFrameHit(
                pointerX = frameCenter - grab / 2f + 1f,
                widthPx = width,
                viewport = viewport,
                loadedRange = range,
                minGrabWidthPx = grab,
            ),
        )
        assertFalse(
            chartMinimapFrameHit(
                pointerX = frameCenter - grab / 2f - 1f,
                widthPx = width,
                viewport = viewport,
                loadedRange = range,
                minGrabWidthPx = grab,
            ),
        )
    }

    private fun point(utcMs: Long, mgDl: Double): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        strand = "local_companion",
    )

    private fun insulinRecord(id: String, utcMs: Long, isAirShot: Boolean): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcMs, utcOffsetSeconds = 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val THREE_DAYS_MS = 3 * DAY_MS
    }
}
