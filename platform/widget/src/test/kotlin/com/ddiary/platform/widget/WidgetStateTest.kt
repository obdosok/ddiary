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

    private val full = WidgetExtension(
        valueColorArgb = 1,
        appArrowText = "\u2197",
        deltaText = "+4",
        spokenSuffix = "in range, app-computed",
    )

    private fun withExtension(minutesAgo: Long) =
        assertIs<WidgetState.Content>(
            buildWidgetState(reading(minutesAgo), emptyList(), NOW, display(), full),
        )

    @Test
    fun appArrowDeltaAndSuffixShowOnlyForAFreshReading() {
        val fresh = withExtension(3)
        assertEquals("\u2197", fresh.displayedArrow())
        assertEquals("+4", fresh.displayedDelta())
        assertEquals("120 mg/dL, in range, app-computed", fresh.spokenDescription("120 mg/dL"))

        val stale = withExtension(22)
        assertNull(stale.displayedArrow())
        assertNull(stale.displayedDelta())
        assertEquals("120 mg/dL", stale.spokenDescription("120 mg/dL"))
    }

    @Test
    fun theSourceArrowWinsOverTheAppArrow() {
        val fresh = withExtension(3)
        val fromSource = fresh.copy(summary = fresh.summary.copy(arrowText = "\u2192"))
        assertEquals("\u2192", fromSource.displayedArrow())
        assertEquals("+4", fromSource.displayedDelta())
    }

    @Test
    fun emptyExtensionChangesNothing() {
        val state = content(reading(3))
        assertNull(state.displayedArrow())
        assertNull(state.displayedDelta())
        assertEquals("120 mg/dL", state.spokenDescription("120 mg/dL"))
    }
}
