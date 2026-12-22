package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChartSleepTapTest {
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
    private val area = ChartSleepArea(plotWidth = 600f, top = 200f, touchPx = 48f)
    private val night = sleepSession("night", start + HOUR_MS, start + 3 * HOUR_MS)
    private val strip = assertNotNull(chartSleepStrip(ChartSleepData(listOf(night)), viewport))

    @Test
    fun aTapInsideTheStripAndInsideTheBarHitsIt() {
        assertEquals(listOf("night"), chartSleepBarHits(strip, area, x = 150f, y = 210f).map { it.session.id })
    }

    @Test
    fun aTapOutsideTheBarHorizontallyMisses() {
        assertTrue(chartSleepBarHits(strip, area, x = 20f, y = 210f).isEmpty())
        assertTrue(chartSleepBarHits(strip, area, x = 400f, y = 210f).isEmpty())
    }

    @Test
    fun theTouchAreaStartsAtTheStripTopAndNeverReachesIntoThePlot() {
        assertTrue(chartSleepBarHits(strip, area, x = 150f, y = 199f).isEmpty())
        assertEquals(1, chartSleepBarHits(strip, area, x = 150f, y = 200f).size)
        assertEquals(1, chartSleepBarHits(strip, area, x = 150f, y = 248f).size)
        assertTrue(chartSleepBarHits(strip, area, x = 150f, y = 249f).isEmpty())
    }

    @Test
    fun aShortBarKeepsAtLeastTheTouchWidth() {
        val short = sleepSession("nap", start + HOUR_MS, start + HOUR_MS + 6 * MINUTE_MS)
        val shortStrip = assertNotNull(chartSleepStrip(ChartSleepData(listOf(short)), viewport))
        val centre = (shortStrip.bars.single().startFraction + shortStrip.bars.single().endFraction) / 2f * 600f

        assertEquals(1, chartSleepBarHits(shortStrip, area, x = centre + 23f, y = 210f).size)
        assertTrue(chartSleepBarHits(shortStrip, area, x = centre + 25f, y = 210f).isEmpty())
    }

    @Test
    fun chartTapHitsReturnsTheSleepTargetUnderTheStripWithoutAnActivityBand() {
        val hits = chartTapHits(emptyList(), null, geometry, tap(x = 150f, y = 210f), strip)

        assertEquals(listOf("sleep:night"), hits.map { it.key })
    }

    @Test
    fun withAnActivityBandTheStripSitsDirectlyUnderIt() {
        val run = ChartActivityData(sessions = listOf(session("run", start, start + HOUR_MS)))
        val band = assertNotNull(chartActivityBand(run, viewport))
        fun hitsAt(y: Float) = chartTapHits(
            emptyList(), band, geometry, tap(x = 150f, y = y).copy(activityTouchPx = 10f), strip,
        ).map { it.key }

        assertTrue(hitsAt(210f).isEmpty())
        assertEquals(listOf("sleep:night"), hitsAt(245f))
    }

    @Test
    fun aMarkerUnderTheFingerWinsOverTheStrip() {
        val marker = ChartMarkerTarget.Sleep(strip.bars.single(), x = 150f, y = 210f)
        val hits = chartTapHits(listOf(marker), null, geometry, tap(x = 150f, y = 210f), strip)

        assertEquals(listOf(marker), hits)
    }

    @Test
    fun withoutAStripNothingIsHit() {
        assertTrue(chartTapHits(emptyList(), null, geometry, tap(x = 150f, y = 210f), null).isEmpty())
    }

    private fun tap(x: Float, y: Float) = ChartTapPoint(
        x = x,
        y = y,
        markerHalfExtentPx = 4f,
        activityTouchPx = 48f,
        activityBandHeightPx = 40f,
        sleepTouchPx = 48f,
        sleepStripHeightPx = 24f,
    )

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
