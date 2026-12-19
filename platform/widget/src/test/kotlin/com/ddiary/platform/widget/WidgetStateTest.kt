package com.ddiary.platform.widget

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class WidgetStateTest {
    private fun content(latest: com.ddiary.diary.GlucoseReading, unit: DisplayUnit = DisplayUnit.MG_DL) =
        assertIs<WidgetState.Content>(buildWidgetState(latest, listOf(latest), NOW, display(unit)))

    @Test
    fun noReadingIsEmpty() {
        assertEquals(WidgetState.Empty, buildWidgetState(null, emptyList(), NOW, display()))
    }

    @Test
    fun normalReadingIsFreshWithValueAndAge() {
        val summary = content(reading(3)).summary

        assertEquals("120", summary.valueText)
        assertEquals("3 min", summary.ageText)
        assertEquals(HomeHeaderFreshness.FRESH, summary.freshness)
    }

    @Test
    fun bothUnitsAreFormatted() {
        assertEquals("mg/dL", content(reading(1)).summary.unitText)
        val mmol = content(reading(1, mgDl = 120.0), DisplayUnit.MMOL_L).summary
        assertEquals("6.7", mmol.valueText)
        assertEquals("mmol/L", mmol.unitText)
    }

    @Test
    fun staleAndNoDataFollowTheHeaderLimits() {
        assertEquals(HomeHeaderFreshness.STALE, content(reading(22)).summary.freshness)
        assertEquals(HomeHeaderFreshness.NO_DATA, content(reading(180)).summary.freshness)
        assertEquals("3 h", content(reading(180)).summary.ageText)
    }

    @Test
    fun loAndHiReadingsStayContent() {
        assertIs<WidgetState.Content>(
            buildWidgetState(reading(2, status = GlucosePlausibilityStatus.LO), emptyList(), NOW, display()),
        )
        assertIs<WidgetState.Content>(
            buildWidgetState(reading(2, status = GlucosePlausibilityStatus.HI), emptyList(), NOW, display()),
        )
    }

    @Test
    fun arrowIsAbsentBecauseTheSourceSentNone() {
        assertNull(content(reading(1)).summary.arrowText)
    }

    @Test
    fun extensionDefaultsToEmpty() {
        assertEquals(WidgetExtension.EMPTY, content(reading(1)).extension)
    }
}
