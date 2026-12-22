package com.ddiary.ui.full.widget

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.forecast.ForecastUiPoint
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WidgetLevelFTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val display = ReadingSummaryDisplay(
        glucose = ManualGlucoseDisplay(DisplayUnit.MG_DL, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
        ageMinutesTemplate = "%1\$d min",
        ageHoursTemplate = "%1\$d h",
        ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    )
    private fun labels(locale: Locale = Locale.US) = WidgetLevelFLabels(
        iobTemplate = "IOB %1\$s",
        cobTemplate = "COB %1\$s",
        lastBolusTemplate = "%1\$s U · %2\$s",
        forecastCaption = "Forecast · a picture, not advice",
        forecastCaptionShort = "Forecast, not advice",
        display = display,
        locale = locale,
    )
    private fun bolus(minutesAgo: Long, units: Double = 4.0) = WidgetBolus(now - minutesAgo * minute, units)
    private fun point(minutesAhead: Long) = ForecastUiPoint(now + minutesAhead * minute, 120.0, 100.0, 140.0)

    @Test
    fun iobCobAndTheLastBolusAreJoined() {
        assertEquals("IOB 1.2 · COB 24 · 4 U · 35 min", widgetInsulinLine(1.24, 23.6, listOf(bolus(35)), now, labels()))
    }

    @Test
    fun iobUsesTheAppLocaleDecimalSeparator() {
        val line = widgetInsulinLine(1.24, 23.6, listOf(bolus(5, 4.5)), now, labels(Locale("ru")))

        assertEquals("IOB 1,2 · COB 24 · 4,5 U · 5 min", line)
    }

    @Test
    fun aFailedSnapshotReadsAnEmDashNeverZero() {
        assertEquals("IOB — · COB —", widgetInsulinLine(null, null, emptyList(), now, labels()))
        assertEquals("IOB — · COB —", widgetInsulinLine(Double.NaN, Double.NaN, emptyList(), now, labels()))
    }

    @Test
    fun zeroIsShownAsZero() {
        assertEquals("IOB 0.0 · COB 0", widgetInsulinLine(0.0, 0.0, emptyList(), now, labels()))
    }

    @Test
    fun theNewestBolusWithinOneHundredFiftyMinutesWins() {
        val doses = listOf(bolus(200), bolus(150, 3.0), bolus(90, 2.0))

        assertEquals(bolus(90, 2.0), lastBolusWithinWindow(doses, now))
        val line = widgetInsulinLine(1.0, 5.0, listOf(bolus(150, 3.0)), now, labels())
        assertEquals("IOB 1.0 · COB 5 · 3 U · 2 h 30 min", line)
    }

    @Test
    fun noBolusInTheWindowLeavesOnlyIobAndCob() {
        assertNull(lastBolusWithinWindow(listOf(bolus(151), bolus(-5)), now))
        assertEquals("IOB 1.0 · COB 5", widgetInsulinLine(1.0, 5.0, listOf(bolus(151)), now, labels()))
    }

    @Test
    fun forecastPointsAreTheNextHourOnly() {
        val points = listOf(point(-5), point(0), point(5), point(60), point(65))

        assertEquals(listOf(5L, 60L), widgetForecastPoints(points, now).map { (it.timeMs - now) / minute })
    }

    @Test
    fun fewerThanTwoPointsMeanNone() {
        assertEquals(emptyList(), widgetForecastPoints(listOf(point(5)), now))
        assertEquals(emptyList(), widgetForecastPoints(emptyList(), now))
    }
}
