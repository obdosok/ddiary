package com.ddiary.ui.reading

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.home.HeaderSourceTrend
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderSource
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LatestReadingSummaryTest {
    @Test
    fun freshReadingInMgDlHasNoArrowWithoutSourceTrend() {
        val summary = summarizeLatestReading(reading(NOW - 3 * MINUTE), NOW, display(DisplayUnit.MG_DL))

        assertEquals("120", summary.valueText)
        assertEquals("mg/dL", summary.unitText)
        assertEquals("3 min", summary.ageText)
        assertNull(summary.arrowText)
        assertEquals(HomeHeaderFreshness.FRESH, summary.freshness)
        assertEquals(HomeHeaderSource.COMPANION, summary.source)
    }

    @Test
    fun mmolUnitUsesOneFractionDigitAndSourceArrowIsPassedThrough() {
        val trend = HeaderSourceTrend(arrowText = "↗", deltaText = "+4")
        val summary = summarizeLatestReading(reading(NOW), NOW, display(DisplayUnit.MMOL_L), trend)

        assertEquals("6.7", summary.valueText)
        assertEquals("mmol/L", summary.unitText)
        assertEquals("↗", summary.arrowText)
    }

    @Test
    fun freshnessFollowsFifteenMinuteAndOneHourLimits() {
        fun freshness(ageMs: Long) =
            summarizeLatestReading(reading(NOW - ageMs), NOW, display(DisplayUnit.MG_DL)).freshness

        assertEquals(HomeHeaderFreshness.FRESH, freshness(15 * MINUTE))
        assertEquals(HomeHeaderFreshness.STALE, freshness(15 * MINUTE + 1))
        assertEquals(HomeHeaderFreshness.STALE, freshness(60 * MINUTE))
        assertEquals(HomeHeaderFreshness.NO_DATA, freshness(60 * MINUTE + 1))
    }

    @Test
    fun ageOverAnHourUsesHoursAndMinutes() {
        val summary = summarizeLatestReading(reading(NOW - 135 * MINUTE), NOW, display(DisplayUnit.MG_DL))

        assertEquals("2 h 15 min", summary.ageText)
    }

    private fun display(unit: DisplayUnit) = ReadingSummaryDisplay(
        glucose = ManualGlucoseDisplay(unit, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
        ageMinutesTemplate = "%1\$d min",
        ageHoursTemplate = "%1\$d h",
        ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    )

    private fun reading(utcEpochMs: Long) = GlucoseReading(
        id = "r-$utcEpochMs",
        value = GlucoseValue.fromMgDl(120.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private companion object {
        const val MINUTE = 60_000L
        const val NOW = 1_800_000_000_000L
    }
}
