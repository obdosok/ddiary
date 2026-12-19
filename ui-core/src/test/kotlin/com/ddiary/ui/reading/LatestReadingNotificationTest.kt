package com.ddiary.ui.reading

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

class LatestReadingNotificationTest {
    private val labels = NotificationLabels(
        waiting = "ddiary · waiting for data",
        staleAgeTemplate = "stale · %1\$s",
        noDataTemplate = "No CGM data for %1\$s",
        trendFromSource = "trend from source",
        companion = "Companion",
        fingerstick = "Fingerstick",
    )

    @Test
    fun normalReadingShowsValueUnitAndLocalTimeWithSourceLine() {
        val text = textFor(reading(NOW - 3 * MINUTE), DisplayUnit.MG_DL)

        assertEquals("120 mg/dL · 12:02", text.title)
        assertEquals("Companion", text.text)
    }

    @Test
    fun sourceArrowAndItsLabelAppearOnlyWhenTheSourceSentOne() {
        val reading = reading(NOW)
        val summary = summarizeLatestReading(reading, NOW, display(DisplayUnit.MG_DL))
            .copy(arrowText = "↗")

        val text = notificationText(summary, reading, labels)

        assertEquals("120 mg/dL ↗ · 12:05", text.title)
        assertEquals("Companion · trend from source", text.text)
    }

    @Test
    fun staleReadingAddsTheStaleAge() {
        val text = textFor(reading(NOW - 22 * MINUTE), DisplayUnit.MG_DL)

        assertEquals("120 mg/dL · 11:43", text.title)
        assertEquals("stale · 22 min · Companion", text.text)
    }

    @Test
    fun noDataReplacesTheValue() {
        val text = textFor(reading(NOW - 3 * 60 * MINUTE), DisplayUnit.MG_DL)

        assertEquals("— · 09:05", text.title)
        assertEquals("No CGM data for 3 h", text.text)
    }

    @Test
    fun emptyStateIsWaitingForData() {
        assertEquals(NotificationText("ddiary · waiting for data", ""), notificationText(null, null, labels))
    }

    @Test
    fun mmolUsesOneFractionDigit() {
        val text = textFor(reading(NOW), DisplayUnit.MMOL_L)

        assertEquals("6.7 mmol/L · 12:05", text.title)
    }

    @Test
    fun fingerstickIsAlwaysFreshAndLabelled() {
        val reading = reading(NOW - 3 * 60 * MINUTE, SourceId.MANUAL)
        val summary = summarizeLatestReading(reading, NOW, display(DisplayUnit.MG_DL))

        assertEquals(HomeHeaderFreshness.FRESH, summary.freshness)
        assertEquals("Fingerstick", notificationText(summary, reading, labels).text)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun textIsReEmittedEveryMinuteSoTheAgeStaysCurrent() = runTest {
        val seen = observeNotificationText(
            latest = flowOf(reading(NOW - 14 * MINUTE)),
            unit = flowOf(DisplayUnit.MG_DL),
            nowMs = { NOW + currentTime },
            displayFor = ::display,
            labels = { labels },
        ).take(2).toList()

        assertEquals("Companion", seen[0].text)
        assertEquals("stale · 16 min · Companion", seen[1].text)
    }

    private fun textFor(reading: GlucoseReading, unit: DisplayUnit): NotificationText =
        notificationText(summarizeLatestReading(reading, NOW, display(unit)), reading, labels)

    private fun display(unit: DisplayUnit) = ReadingSummaryDisplay(
        glucose = ManualGlucoseDisplay(unit, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
        ageMinutesTemplate = "%1\$d min",
        ageHoursTemplate = "%1\$d h",
        ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    )

    private fun reading(utcEpochMs: Long, source: SourceId = SourceId.LOCAL_COMPANION) = GlucoseReading(
        id = "r-$utcEpochMs",
        value = GlucoseValue.fromMgDl(120.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private companion object {
        const val MINUTE = 60_000L

        // 2027-01-15 12:05:00 UTC
        const val NOW = 1_800_014_700_000L
    }
}
