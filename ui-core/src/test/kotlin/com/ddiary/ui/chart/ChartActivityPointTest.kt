package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartActivityPointTest {
    private val start = 36 * HOUR_MS
    private val viewport = ChartViewport(start, start + 6 * HOUR_MS)
    private val formatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.UK, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.UK,
    )
    private val geometry = ChartGeometry(
        size = ChartSize(width = 360f, height = 200f),
        viewport = viewport,
        points = emptyList(),
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )
    private val noon = start + 3 * HOUR_MS
    private val data = ChartActivityData(
        samples = listOf(
            ActivityMetric.HEART_RATE at noon value 92.0,
            ActivityMetric.STEPS at noon value 50.0,
            ActivityMetric.STEPS at noon + MINUTE_MS value 70.0,
        ),
        sessions = listOf(session("run", start + 4 * HOUR_MS, start + 5 * HOUR_MS)),
    )

    @Test
    fun aTapOnTheBandOutsideASessionReportsHeartRateAndSteps() {
        val point = assertNotNull(chartActivityPointAt(data, noon))

        assertEquals(ChartActivityPoint(noon, heartRate = 92, steps = 60), point)
    }

    @Test
    fun heartRateIsTheNearestSampleWithinAMinute() {
        assertEquals(92, chartActivityPointAt(data, noon + MINUTE_MS)?.heartRate)
        assertNull(chartActivityPointAt(data, noon + MINUTE_MS + 1)?.heartRate)
    }

    @Test
    fun stepsComeFromTheFiveMinuteBinOfTheTap() {
        assertEquals(60, chartActivityPointAt(data, noon + 4 * MINUTE_MS)?.steps)
        assertNull(chartActivityPointAt(data, noon + 5 * MINUTE_MS))
    }

    @Test
    fun nothingKnownGivesNoMessage() {
        assertNull(chartActivityPointAt(data, start + 30 * MINUTE_MS))
    }

    @Test
    fun theTapPositionMapsToTimeInThePlot() {
        val hit = chartActivityPointTap(data, emptyList(), geometry, tap(x = 180f, y = 220f))

        assertEquals(noon, hit?.utcMs)
        assertEquals(92, hit?.heartRate)
    }

    @Test
    fun aTapOutsideTheBandRowsGivesNoMessage() {
        assertNull(chartActivityPointTap(data, emptyList(), geometry, tap(x = 180f, y = 199f)))
        assertNull(chartActivityPointTap(data, emptyList(), geometry, tap(x = 180f, y = 241f)))
        assertNull(chartActivityPointTap(data, emptyList(), geometry, tap(x = -1f, y = 220f)))
        assertNull(chartActivityPointTap(data, emptyList(), geometry, tap(x = 361f, y = 220f)))
    }

    @Test
    fun anyHitKeepsPrecedenceOverTheMessage() {
        val hits = chartTapHits(emptyList(), band(), geometry, tap(x = 270f, y = 220f))
        assertTrue(hits.single() is ChartMarkerTarget.Activity)

        assertNull(chartActivityPointTap(data, hits, geometry, tap(x = 270f, y = 220f)))
    }

    @Test
    fun aSleepBarUnderTheFingerWinsOverTheMessage() {
        val sleep = ChartSleepData(sessions = listOf(sleepSession("nap", noon - HOUR_MS, noon + HOUR_MS)))
        val strip = assertNotNull(chartSleepStrip(sleep, viewport))
        val hits = chartTapHits(emptyList(), band(), geometry, tap(x = 180f, y = 240f), sleep = strip)

        assertTrue(hits.single() is ChartMarkerTarget.Sleep)
        assertNull(chartActivityPointTap(data, hits, geometry, tap(x = 180f, y = 240f)))
    }

    @Test
    fun withoutABandThereIsNoMessage() {
        assertNull(chartActivityPointTap(ChartActivityData(), emptyList(), geometry, tap(x = 180f, y = 220f)))
        assertNull(chartActivityPointTap(data, emptyList(), null, tap(x = 180f, y = 220f)))
    }

    @Test
    fun textNamesTimeAndWhatIsKnown() {
        val labels = labels()
        val time = chartMarkerTimeText(noon, 0, Locale.UK)

        fun text(heartRate: Int?, steps: Int?) =
            chartActivityPointText(ChartActivityPoint(noon, heartRate, steps), content(), labels)

        assertEquals("$time · 92 bpm · 60 steps/min", text(92, 60))
        assertEquals("$time · 92 bpm", text(92, null))
        assertEquals("$time · 60 steps/min", text(null, 60))
    }

    @Test
    fun bandDescriptionNamesStepsOnlyWhenTheStripShows() {
        val withStrip = assertNotNull(chartActivityBand(data, viewport))
        val text = chartActivityBandDescription(withStrip, Locale.UK, labels())
        assertEquals("Heart rate, 92 to 92 bpm. Steps, up to 60 per minute", text)

        val heartOnly = assertNotNull(chartActivityBand(ChartActivityData(samples = data.samples.take(1)), viewport))
        val heartText = chartActivityBandDescription(heartOnly, Locale.UK, labels())
        assertEquals("Heart rate, 92 to 92 bpm", heartText)
    }

    private fun labels() = testActivityLabels()

    private fun band() = assertNotNull(chartActivityBand(data, viewport))

    private fun tap(x: Float, y: Float) =
        ChartTapPoint(
            x, y,
            markerHalfExtentPx = 24f,
            activityTouchPx = 48f,
            activityBandHeightPx = 40f,
            sleepTouchPx = 48f,
            sleepStripHeightPx = 24f,
        )

    private fun content() = ChartCanvasState(
        points = emptyList(),
        viewport = viewport,
        span = ChartSpan.SIX_HOURS,
        formatting = formatting,
        offsetSecondsAt = { 0 },
    )

    private infix fun ActivityMetric.at(utcMs: Long) = Pair(this, utcMs)

    private infix fun Pair<ActivityMetric, Long>.value(value: Double) = ChartActivitySample(first, second, value)

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val MINUTE_MS = 60_000L
    }
}
