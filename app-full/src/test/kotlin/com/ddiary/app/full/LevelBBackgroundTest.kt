package com.ddiary.app.full

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.home.LevelBGlance
import com.ddiary.ui.reading.NotificationLabels
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class LevelBBackgroundTest {
    private val labels = NotificationLabels(
        waiting = "ddiary · waiting for data",
        staleAgeTemplate = "stale · %1\$s",
        noDataTemplate = "No CGM data for %1\$s",
        trendFromSource = "trend from source",
        companion = "Companion",
        fingerstick = "Fingerstick",
    )
    private val display = ReadingSummaryDisplay(
        glucose = ManualGlucoseDisplay(
            DisplayUnit.MG_DL,
            GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L")),
        ),
        ageMinutesTemplate = "%1\$d min",
        ageHoursTemplate = "%1\$d h",
        ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    )
    private val glance = LevelBGlance(
        rangeBandMgDl = 70.0 to 180.0,
        status = null,
        rangeText = "above range",
        valueColorArgb = 1,
        valueColorNightArgb = 2,
        appArrowText = "↗",
        deltaText = "+4",
        spokenSuffix = "above range, rising, plus 4 in 5 minutes, app-computed",
    )

    private fun reading(ageMin: Long) = GlucoseReading(
        id = "r",
        value = GlucoseValue.fromMgDl(142.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(NOW - ageMin * MINUTE, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = NOW,
    )

    private fun text(ageMin: Long, glance: LevelBGlance?) =
        levelBNotificationText(reading(ageMin), NOW, display, labels, glance)

    @Test
    fun freshReadingShowsTheDeltaAfterTheArrowAndTheRangeText() {
        val text = text(3, glance)

        assertEquals("142 mg/dL ↗ +4 · 07:57", text.title)
        assertEquals("above range", text.text)
    }

    @Test
    fun staleReadingStaysLevelA() {
        val text = text(22, glance)

        assertEquals("142 mg/dL · 07:38", text.title)
        assertEquals("stale · 22 min · Companion", text.text)
    }

    @Test
    fun noReadingKeepsTheWaitingTitle() {
        assertEquals(
            "ddiary · waiting for data",
            levelBNotificationText(null, NOW, display, labels, glance).title,
        )
    }

    @Test
    fun widgetExtensionCarriesTheReadyToDrawFields() {
        val extension = glance.toWidgetExtension()

        assertEquals(70.0 to 180.0, extension.rangeBandMgDl)
        assertEquals(1, extension.valueColorArgb)
        assertEquals(2, extension.valueColorNightArgb)
        assertEquals("+4", extension.deltaText)
        assertEquals("↗", extension.appArrowText)
        assertEquals(glance.spokenSuffix, extension.spokenSuffix)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val NOW = 1_800_000_000_000L
    }
}
