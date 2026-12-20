package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChartActivityTapTest {
    private val start = 36 * HOUR_MS
    private val viewport = ChartViewport(start, start + 6 * HOUR_MS)
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.UK, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.UK,
    )
    private val geometry = ChartGeometry(
        size = ChartSize(width = 600f, height = 200f),
        viewport = viewport,
        points = emptyList(),
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )
    private val strip = ChartActivityStrip(plotWidth = 600f, top = 200f, touchPx = 48f)
    private val wide = session("wide", start + HOUR_MS, start + 3 * HOUR_MS)
    private val band = assertNotNull(
        chartActivityBand(ChartActivityData(sessions = listOf(wide)), viewport),
    )

    @Test
    fun aTapInsideTheStripAndInsideTheSpanHitsIt() {
        val hits = spanHits(x = 150f, y = 220f)

        assertEquals(listOf("wide"), hits.map { it.session.id })
    }

    @Test
    fun aTapOutsideTheSpanHorizontallyMisses() {
        assertTrue(spanHits(x = 20f, y = 220f).isEmpty())
        assertTrue(spanHits(x = 400f, y = 220f).isEmpty())
    }

    @Test
    fun theStripNeverReachesIntoThePlotAbove() {
        assertTrue(spanHits(x = 150f, y = 199f).isEmpty())
        assertEquals(1, spanHits(x = 150f, y = 200f).size)
    }

    @Test
    fun theTouchAreaIsFortyEightPxTallBelowTheStripTop() {
        assertEquals(1, spanHits(x = 150f, y = 248f).size)
        assertTrue(spanHits(x = 150f, y = 249f).isEmpty())
    }

    @Test
    fun aShortSpanKeepsAFortyEightPxWideTouchArea() {
        val short = session("short", start + 3 * HOUR_MS, start + 3 * HOUR_MS + 5 * MINUTE_MS)
        val shortBand = assertNotNull(chartActivityBand(ChartActivityData(sessions = listOf(short)), viewport))
        val centre = 300f + 0.5f * (600f / 72f)

        assertEquals(1, chartActivitySpanHits(shortBand, strip, centre + 24f, 220f).size)
        assertTrue(chartActivitySpanHits(shortBand, strip, centre + 25f, 220f).isEmpty())
    }

    @Test
    fun aTapThatHitsAMarkerGoesToTheMarkerNotTheSpan() {
        val finger = ChartPoint(
            utcMs = start + 2 * HOUR_MS,
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(20.0),
            status = GlucosePlausibilityStatus.OK,
            strand = "manual",
            isManual = true,
            id = "finger",
        )
        val withFinger = ChartGeometry(
            size = ChartSize(width = 600f, height = 200f),
            viewport = viewport,
            points = listOf(finger),
            formatting = formatting,
            offsetSecondsAt = { 0 },
        )
        val markers = chartMarkerTargets(emptyList(), withFinger, 18f)
        val markerX = withFinger.xFor(finger.utcMs)
        val tapY = 205f

        assertTrue(abs(withFinger.yFor(20.0) - tapY) <= 24f)
        assertEquals(1, chartActivitySpanHits(band, strip, markerX, tapY).size)
        val hits = chartTapHits(markers, band, withFinger, tap(markerX, tapY))

        assertEquals(1, hits.size)
        assertTrue(hits.single() is ChartMarkerTarget.Fingerstick)
    }

    @Test
    fun aTapOnNoMarkerFallsThroughToTheSpanTarget() {
        val hits = chartTapHits(emptyList(), band, geometry, tap(150f, 220f))

        val target = hits.single() as ChartMarkerTarget.Activity
        assertEquals("wide", target.span.session.id)
        assertEquals(100f, target.x)
        assertEquals(220f, target.y)
        assertEquals(start + HOUR_MS, target.utcMs)
    }

    @Test
    fun withoutABandOnlyMarkersAreHit() {
        assertTrue(chartTapHits(emptyList(), null, geometry, tap(150f, 220f)).isEmpty())
    }

    @Test
    fun anActivityTargetIsActionableAndHasNoRecordRef() {
        val target = chartActivityTargets(band, 600f, 200f, 40f).single()

        assertTrue(chartMarkerIsActionable(target))
        assertEquals(null, chartMarkerRecordRef(target))
        assertEquals(null, chartMarkerMealEvent(target))
        assertEquals("activity:wide", target.key)
    }

    @Test
    fun menuLineNamesTheTypeAndTheTimeRange() {
        val line = chartActivityMenuLine(wide, content(), labels())

        assertEquals("Running · 13:00 to 15:00", line)
    }

    @Test
    fun detailLinesListTypeRangeDurationIntensityAndSource() {
        val manual = session("m", start + HOUR_MS, start + HOUR_MS + 45 * MINUTE_MS).copy(
            type = ActivityType.CYCLING,
            intensity = ActivityIntensity.MODERATE,
            source = SourceId.MANUAL,
        )

        assertEquals(
            listOf("Cycling", "13:00 to 13:45", "45 min", "Intensity: Moderate", "Source: Manual"),
            chartActivityDetailLines(manual, content(), labels()),
        )
    }

    @Test
    fun detailLinesSkipTheIntensityWhenNotSetAndNameTheImportedSource() {
        assertEquals(
            listOf("Running", "13:00 to 15:00", "120 min", "Source: Health Connect"),
            chartActivityDetailLines(wide, content(), labels()),
        )
    }

    @Test
    fun aSpanReadsItsTypeAndTimeRangeForAccessibility() {
        assertEquals("Running, 13:00 to 15:00", chartActivityDescription(wide, content(), labels()))
    }

    @Test
    fun theBandReadsLowestAndHighestOfTheVisibleWindowWithoutZoneWords() {
        val hrBand = ChartActivityBandState(ChartActivityScale.HEART_RATE, emptyList(), emptyList(), 62, 141)
        val stepsBand = ChartActivityBandState(ChartActivityScale.STEPS, emptyList(), emptyList(), 0, 96)
        val emptyBand = ChartActivityBandState(ChartActivityScale.HEART_RATE, emptyList(), emptyList(), null, null)

        assertEquals("Heart rate, 62 to 141 bpm", chartActivityBandDescription(hrBand, Locale.UK, labels()))
        assertEquals("Steps, 0 to 96 per minute", chartActivityBandDescription(stepsBand, Locale.UK, labels()))
        assertEquals(
            "No heart rate or steps in this window",
            chartActivityBandDescription(emptyBand, Locale.UK, labels()),
        )
    }

    @Test
    fun theScaleLabelFollowsTheDrawnMetric() {
        assertEquals("180 bpm", labels().scaleLabel(ChartActivityScale.HEART_RATE))
        assertEquals("160 steps/min", labels().scaleLabel(ChartActivityScale.STEPS))
    }

    private fun spanHits(x: Float, y: Float) = chartActivitySpanHits(band, strip, x, y)

    private fun tap(x: Float, y: Float) =
        ChartTapPoint(x, y, markerHalfExtentPx = 24f, activityTouchPx = 48f, activityBandHeightPx = 40f)

    private fun content() = ChartCanvasState(
        points = emptyList(),
        viewport = viewport,
        span = ChartSpan.SIX_HOURS,
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )

    private fun labels() = ChartActivityLabels(
        types = ActivityType.entries.associateWith { it.code.replaceFirstChar(Char::uppercase) } +
            (ActivityType.RUNNING to "Running") +
            (ActivityType.CYCLING to "Cycling"),
        intensities = ActivityIntensity.entries.associateWith { it.code.replaceFirstChar(Char::uppercase) },
        sourceManual = "Manual",
        sourceHealthConnect = "Health Connect",
        menuLine = "%1\$s · %2\$s",
        range = "%1\$s to %2\$s",
        duration = "%1\$d min",
        intensityLine = "Intensity: %1\$s",
        sourceLine = "Source: %1\$s",
        sessionDescription = "%1\$s, %2\$s to %3\$s",
        scaleBpm = "180 bpm",
        scaleSteps = "160 steps/min",
        heartRateDescription = "Heart rate, %1\$d to %2\$d bpm",
        stepsDescription = "Steps, %1\$d to %2\$d per minute",
        emptyDescription = "No heart rate or steps in this window",
    )

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val MINUTE_MS = 60_000L
    }
}
