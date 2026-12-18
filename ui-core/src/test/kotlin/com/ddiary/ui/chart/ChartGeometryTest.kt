package com.ddiary.ui.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartGeometryTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun mapsTimeAndValueIntoThePlotArea() {
        val viewport = ChartViewport(utc(2026, 12, 15, 10, 0), utc(2026, 12, 15, 16, 0))
        val geometry = geometry(viewport = viewport, size = ChartSize(width = 300f, height = 200f))

        assertEquals(0f, geometry.xFor(utc(2026, 12, 15, 10, 0)))
        assertEquals(150f, geometry.xFor(utc(2026, 12, 15, 13, 0)))
        assertEquals(300f, geometry.xFor(utc(2026, 12, 15, 16, 0)))
        assertEquals(200f, geometry.yFor(40.0))
        assertEquals(100f, geometry.yFor(145.0))
        assertEquals(0f, geometry.yFor(250.0))
    }

    @Test
    fun mgDlGridlinesRunFromFiftyToTwoHundredFiftyByDefault() {
        val geometry = geometry(unit = DisplayUnit.MG_DL)

        assertEquals(40.0, geometry.axes.minMgDl)
        assertEquals(250.0, geometry.axes.maxMgDl)
        assertEquals((50..250 step 50).map { it.toDouble() }, geometry.axes.yTicks.map { it.mgDl })
        assertEquals((50..250 step 50).map { it.toString() }, geometry.axes.yTicks.map { it.label })
    }

    @Test
    fun defaultMaximumStaysAtTwoHundredFiftyWhenVisibleValuesAreBelowIt() {
        val geometry = geometry(points = listOf(point(utc(2026, 12, 15, 11, 0), 180.0)))

        assertEquals(250.0, geometry.axes.maxMgDl)
        assertEquals((50..250 step 50).map { it.toDouble() }, geometry.axes.yTicks.map { it.mgDl })
    }

    @Test
    fun visibleValueAboveTwoHundredFiftyExtendsTheAxisToThreeHundred() {
        val geometry = geometry(points = listOf(point(utc(2026, 12, 15, 11, 0), 260.0)))

        assertEquals(300.0, geometry.axes.maxMgDl)
        assertEquals((50..300 step 50).map { it.toDouble() }, geometry.axes.yTicks.map { it.mgDl })
    }

    @Test
    fun mgDlAxisExtendsUpwardsInFiftyStepsToFiveHundredWhenAVisibleValueIsHigher() {
        val geometry = geometry(points = listOf(point(utc(2026, 12, 15, 11, 0), 480.0)))

        assertEquals(500.0, geometry.axes.maxMgDl)
        assertEquals((50..500 step 50).map { it.toDouble() }, geometry.axes.yTicks.map { it.mgDl })
        assertEquals(0f, geometry.yFor(500.0))
    }

    @Test
    fun mgDlAxisCapsAtFiveHundredAndNeverRescalesBelowForty() {
        val high = geometry(points = listOf(point(utc(2026, 12, 15, 11, 0), 600.0)))
        val low = geometry(points = listOf(point(utc(2026, 12, 15, 11, 0), 35.0)))

        assertEquals(500.0, high.axes.maxMgDl)
        assertEquals(40.0, low.axes.minMgDl)
        assertEquals(250.0, low.axes.maxMgDl)
        assertEquals(200f, low.yFor(35.0))
        assertEquals(50.0, low.axes.yTicks.first().mgDl)
    }

    @Test
    fun mmolLTicksRunFromThreeToTwelveUnderTheDefaultTwoHundredFiftyTop() {
        val geometry = geometry(unit = DisplayUnit.MMOL_L)

        assertEquals(40.0, geometry.axes.minMgDl)
        assertEquals(250.0, geometry.axes.maxMgDl)
        assertEquals(listOf("3.0", "6.0", "9.0", "12.0"), geometry.axes.yTicks.map { it.label })
        assertEquals(
            listOf(3, 6, 9, 12).map { mmol -> GlucoseValue.fromMmolL(mmol.toDouble()).mgDl },
            geometry.axes.yTicks.map { it.mgDl },
        )
    }

    @Test
    fun mmolLTicksExtendWithTheMgDlTopWhenAVisibleValueIsAboveTwoHundredFifty() {
        val geometry = geometry(
            points = listOf(point(utc(2026, 12, 15, 11, 0), 260.0)),
            unit = DisplayUnit.MMOL_L,
        )

        assertEquals(300.0, geometry.axes.maxMgDl)
        assertEquals(listOf("3.0", "6.0", "9.0", "12.0", "15.0"), geometry.axes.yTicks.map { it.label })
    }

    @Test
    fun mmolLTicksExtendInsideTheSameMgDlCeiling() {
        val geometry = geometry(
            points = listOf(point(utc(2026, 12, 15, 11, 0), 400.0)),
            unit = DisplayUnit.MMOL_L,
        )

        assertEquals(400.0, geometry.axes.maxMgDl)
        assertEquals(listOf("3.0", "6.0", "9.0", "12.0", "15.0", "18.0", "21.0"), geometry.axes.yTicks.map { it.label })
    }

    @Test
    fun xTicksAreHourlyForSpansUpToSixHours() {
        val geometry = geometry(
            viewport = ChartViewport(utc(2026, 12, 15, 10, 15), utc(2026, 12, 15, 13, 15)),
        )

        assertEquals(
            listOf(utc(2026, 12, 15, 11, 0), utc(2026, 12, 15, 12, 0), utc(2026, 12, 15, 13, 0)),
            geometry.axes.xTicks.map { it.utcMs },
        )
        assertTrue(geometry.axes.xTicks.all { it.label.isNotEmpty() })
    }

    @Test
    fun xTicksAreEverySixHoursForSpansUpToTwentyFourHours() {
        val geometry = geometry(
            viewport = ChartViewport(utc(2026, 12, 15, 10, 0), utc(2026, 12, 16, 10, 0)),
        )

        assertEquals(
            listOf(
                utc(2026, 12, 15, 12, 0),
                utc(2026, 12, 15, 18, 0),
                utc(2026, 12, 16, 0, 0),
                utc(2026, 12, 16, 6, 0),
            ),
            geometry.axes.xTicks.map { it.utcMs },
        )
    }

    @Test
    fun xTicksAreDatesForThreeDaysAndMidnightLinesUseTheOffsetsLocalMidnight() {
        val offsetSeconds = 7_200
        val geometry = geometry(
            viewport = ChartViewport(utc(2026, 12, 15, 12, 0), utc(2026, 12, 18, 12, 0)),
            offsetSecondsAt = { offsetSeconds },
        )

        val midnights = listOf(
            utc(2026, 12, 15, 22, 0),
            utc(2026, 12, 16, 22, 0),
            utc(2026, 12, 17, 22, 0),
        )
        assertEquals(midnights, geometry.axes.xTicks.map { it.utcMs })
        assertEquals(listOf("16 December", "17 December", "18 December"), geometry.axes.xTicks.map { it.label })
        assertEquals(midnights.map { geometry.xFor(it) }, geometry.axes.midnightLinesX)
    }

    @Test
    fun midnightLineAppearsOnAShorterSpanWithANonZeroOffset() {
        val offsetSeconds = 7_200
        val geometry = geometry(
            viewport = ChartViewport(utc(2026, 12, 15, 21, 0), utc(2026, 12, 16, 3, 0)),
            offsetSecondsAt = { offsetSeconds },
        )

        assertEquals(listOf(geometry.xFor(utc(2026, 12, 15, 22, 0))), geometry.axes.midnightLinesX)
    }

    @Test
    fun breaksAStrandOnlyWhenTwoConsecutivePointsAreMoreThanFifteenMinutesApart() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.THREE_HOURS.millis)
        val exactlyFifteen = geometry(
            viewport = viewport,
            points = listOf(point(start, 100.0), point(start + 15 * 60_000L, 110.0)),
        )
        val oneMillisecondMore = geometry(
            viewport = viewport,
            points = listOf(point(start, 100.0), point(start + 15 * 60_000L + 1, 110.0)),
        )

        assertEquals(1, exactlyFifteen.strands.size)
        assertEquals(2, exactlyFifteen.strands.single().size)
        assertEquals(2, oneMillisecondMore.strands.size)
        assertTrue(oneMillisecondMore.strands.all { it.size == 1 })
    }

    @Test
    fun groupsOverlappingChannelsIntoTwoSeparateStrands() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val geometry = geometry(
            viewport = viewport,
            points = listOf(
                point(start + 60_000, 100.0, strand = "xdrip_sgv"),
                point(start, 110.0, strand = "libre_ble"),
                point(start + 300_000, 105.0, strand = "xdrip_sgv"),
                point(start + 240_000, 115.0, strand = "libre_ble"),
            ),
        )

        assertEquals(listOf("libre_ble", "xdrip_sgv"), geometry.strands.map { it.first().strand })
        assertEquals(listOf(start, start + 240_000), geometry.strands[0].map { it.utcMs })
        assertEquals(listOf(start + 60_000, start + 300_000), geometry.strands[1].map { it.utcMs })
    }

    @Test
    fun overlappingSourceChannelsWithinSixtySecondsProduceTwoSeparateStrandsWithoutAZigzag() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val geometry = geometry(
            viewport = viewport,
            points = listOf(
                ChartPoint.from(reading("l1", start, 110.0, "libre_ble")),
                ChartPoint.from(reading("x1", start + 30_000, 100.0, "xdrip_sgv")),
                ChartPoint.from(reading("l2", start + 300_000, 115.0, "libre_ble")),
                ChartPoint.from(reading("x2", start + 330_000, 105.0, "xdrip_sgv")),
            ),
        )

        assertEquals(2, geometry.strands.size)
        assertEquals(listOf("libre_ble", "xdrip_sgv"), geometry.strands.map { it.first().strand })
        assertEquals(listOf(start, start + 300_000), geometry.strands[0].map { it.utcMs })
        assertEquals(listOf(start + 30_000, start + 330_000), geometry.strands[1].map { it.utcMs })
    }

    @Test
    fun loAndHiAreEdgeMarkersInsteadOfLinePoints() {
        val viewport = ChartViewport(utc(2026, 12, 15, 10, 0), utc(2026, 12, 15, 16, 0))
        val geometry = geometry(
            viewport = viewport,
            size = ChartSize(width = 300f, height = 200f),
            points = listOf(
                point(utc(2026, 12, 15, 11, 0), 120.0),
                point(utc(2026, 12, 15, 12, 0), 40.0, status = GlucosePlausibilityStatus.LO),
                point(utc(2026, 12, 15, 13, 0), 400.0, status = GlucosePlausibilityStatus.HI),
                point(utc(2026, 12, 15, 14, 0), 200.0, status = GlucosePlausibilityStatus.IMPLAUSIBLE),
            ),
        )

        assertEquals(listOf(utc(2026, 12, 15, 11, 0)), geometry.strands.flatten().map { it.utcMs })
        assertEquals(2, geometry.edgeMarkers.size)
        assertEquals(ChartGeometry.Edge.BOTTOM, geometry.edgeMarkers[0].edge)
        assertEquals(200f, geometry.edgeMarkers[0].y)
        assertEquals(geometry.xFor(utc(2026, 12, 15, 12, 0)), geometry.edgeMarkers[0].x)
        assertEquals(ChartGeometry.Edge.TOP, geometry.edgeMarkers[1].edge)
        assertEquals(0f, geometry.edgeMarkers[1].y)
    }

    @Test
    fun nearestPointSnapsToTheClosestVisibleReadingByTime() {
        val viewport = ChartViewport(utc(2026, 12, 15, 10, 0), utc(2026, 12, 15, 16, 0))
        val points = listOf(
            point(utc(2026, 12, 15, 11, 0), 100.0),
            point(utc(2026, 12, 15, 12, 0), 110.0),
            point(utc(2026, 12, 15, 13, 0), 120.0),
        )
        val geometry = geometry(viewport = viewport, points = points)

        assertEquals(points[0], geometry.nearestPoint(utc(2026, 12, 15, 11, 0) + 40_000))
        assertEquals(points[2], geometry.nearestPoint(utc(2026, 12, 15, 13, 0) - 40_000))
        assertEquals(points[1], geometry.nearestPoint(utc(2026, 12, 15, 12, 0) + 30_000))
        assertNull(geometry(points = emptyList()).nearestPoint(utc(2026, 12, 15, 12, 0)))
    }

    @Test
    fun manualReadingsAreMarkersThatNeverJoinOrSplitAStrand() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.THREE_HOURS.millis)
        val first = point(start + 60_000, 100.0)
        val manual = point(start + 120_000, 110.0, isManual = true)
        val second = point(start + 180_000, 120.0)
        val manualOutOfRange = point(
            start + 240_000,
            200.0,
            status = GlucosePlausibilityStatus.OUT_OF_RANGE,
            isManual = true,
        )
        val geometry = geometry(
            viewport = viewport,
            points = listOf(first, manual, second, manualOutOfRange),
        )

        assertEquals(1, geometry.strands.size)
        assertEquals(listOf(first, second), geometry.strands.single())
        assertEquals(listOf(manual, manualOutOfRange), geometry.manualPoints)
        assertEquals(manual, geometry.nearestPoint(manual.utcMs))
    }

    @Test
    fun strandsReachTheViewportEdgesWithAFifteenMinuteBuffer() {
        val start = utc(2026, 12, 15, 10, 0)
        val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
        val tenBefore = point(start - 10 * 60_000, 480.0)
        val atStart = point(start, 105.0)
        val twentyBefore = point(start - 20 * 60_000, 100.0)
        val tenAfterEnd = point(viewport.endUtcMs + 10 * 60_000, 110.0, status = GlucosePlausibilityStatus.LO)
        val geometry = geometry(
            viewport = viewport,
            points = listOf(tenBefore, atStart, twentyBefore, tenAfterEnd),
        )

        assertEquals(1, geometry.strands.size)
        assertEquals(listOf(tenBefore, atStart), geometry.strands.single())
        assertEquals(250.0, geometry.axes.maxMgDl)
        assertTrue(geometry.edgeMarkers.isEmpty())
        assertEquals(atStart, geometry.nearestPoint(twentyBefore.utcMs))
    }

    @Test
    fun xTicksDeduplicateSkippedLocalHoursByUtcInstant() {
        val transition = utc(2026, 3, 29, 1, 0)
        val geometry = geometry(
            viewport = ChartViewport(utc(2026, 3, 29, 0, 0), utc(2026, 3, 29, 4, 0)),
            offsetSecondsAt = { if (it >= transition) 3_600 else 0 },
        )
        val tickInstants = geometry.axes.xTicks.map { it.utcMs }

        assertEquals(tickInstants.distinct(), tickInstants)
        assertEquals(
            listOf(
                utc(2026, 3, 29, 0, 0),
                transition,
                utc(2026, 3, 29, 2, 0),
                utc(2026, 3, 29, 3, 0),
            ),
            tickInstants,
        )
    }

    @Test
    fun showsDotsOnlyWhenTheSpanIsSixHoursOrLess() {
        val now = utc(2026, 12, 15, 16, 0)

        assertTrue(geometry(viewport = ChartViewport.endingAt(now, ChartSpan.THREE_HOURS)).showDots)
        assertTrue(geometry(viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS)).showDots)
        assertFalse(geometry(viewport = ChartViewport.endingAt(now, ChartSpan.TWENTY_FOUR_HOURS)).showDots)
        assertFalse(geometry(viewport = ChartViewport.endingAt(now, ChartSpan.THREE_DAYS)).showDots)
    }

    private fun geometry(
        viewport: ChartViewport = ChartViewport(utc(2026, 12, 15, 10, 0), utc(2026, 12, 15, 16, 0)),
        points: List<ChartPoint> = emptyList(),
        unit: DisplayUnit = DisplayUnit.MG_DL,
        offsetSecondsAt: (Long) -> Int = { 0 },
        size: ChartSize = ChartSize(width = 300f, height = 200f),
    ) = ChartGeometry(
        size = size,
        viewport = viewport,
        points = points,
        formatting = ChartFormatting(unit = unit, formatter = formatter, locale = Locale.ENGLISH),
        offsetSecondsAt = offsetSecondsAt,
    )

    private fun reading(
        id: String,
        utcMs: Long,
        mgDl: Double,
        channel: String,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = utcMs, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
        sourceChannel = channel,
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        strand: String = "libre_ble",
        isManual: Boolean = false,
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = strand,
        isManual = isManual,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
}
