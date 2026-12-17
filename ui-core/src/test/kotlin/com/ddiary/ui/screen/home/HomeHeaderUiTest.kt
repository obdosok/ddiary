package com.ddiary.ui.screen.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeaderUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun freshCompanionReadingShowsValueUnitAndMetaWithMergedDescription() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(3),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
            ),
        )
        composeRule.onNode(
            hasText("124") and
                hasText("mg/dL") and
                hasText("Companion · 3 min ago"),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Glucose 124 mg/dL, Companion, 3 minutes ago").assertIsDisplayed()
    }

    @Test
    fun staleCardIsALiveRegionWithWorking48DpButtonsAndStaleDescription() {
        var refreshCalls = 0
        var sourceCalls = 0
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(22),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
                freshness = HomeHeaderFreshness.STALE,
            ),
            onRefresh = { refreshCalls += 1 },
            onOpenSources = { sourceCalls += 1 },
        )
        composeRule.onNode(
            hasText("124") and hasText("stale"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Last value 22 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("waiting for a new value").assertIsDisplayed()
        assertEquals(
            LiveRegionMode.Polite,
            composeRule.onNodeWithText("Last value 22 min ago").fetchSemanticsNode()
                .config[SemanticsProperties.LiveRegion],
        )
        composeRule.onNodeWithContentDescription(
            "Glucose 124 mg/dL, Companion, 22 minutes ago, stale",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Refresh")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("Sources")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, refreshCalls)
        assertEquals(1, sourceCalls)
    }

    @Test
    fun staleCardHidesButtonsWhenCallbacksAreNull() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(22),
                isOutOfRange = false,
                freshness = HomeHeaderFreshness.STALE,
            ),
        )
        composeRule.onNodeWithText("Last value 22 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").assertDoesNotExist()
        composeRule.onNodeWithText("Sources").assertDoesNotExist()
    }

    @Test
    fun noDataShowsDashAndTheSyncResultSecondLineOrOmitsItWhenNull() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Hours(3),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
                freshness = HomeHeaderFreshness.NO_DATA,
                syncResult = HeaderSyncResult.NOT_RESPONDING,
            ),
            onRefresh = {},
            onOpenSources = {},
        )
        composeRule.onNode(
            hasText("—") and hasText("mg/dL"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("No CGM data for 3 h").assertIsDisplayed()
        composeRule.onNodeWithText("the companion is not responding").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").assertIsDisplayed()
        composeRule.onNodeWithText("Sources").assertIsDisplayed()
    }

    @Test
    fun noDataShowsNoNewReadingsAsTheSecondLine() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.HoursMinutes(1, 1),
                isOutOfRange = false,
                freshness = HomeHeaderFreshness.NO_DATA,
                syncResult = HeaderSyncResult.NO_NEW_READINGS,
            ),
        )
        composeRule.onNodeWithText("No CGM data for 1 h 1 min").assertIsDisplayed()
        composeRule.onNodeWithText("no new readings").assertIsDisplayed()
    }

    @Test
    fun noDataOmitsTheSecondLineWhenSyncResultIsNull() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Hours(3),
                isOutOfRange = false,
                freshness = HomeHeaderFreshness.NO_DATA,
            ),
        )
        composeRule.onNodeWithText("No CGM data for 3 h").assertIsDisplayed()
        composeRule.onNodeWithText("the companion is not responding").assertDoesNotExist()
        composeRule.onNodeWithText("no new readings").assertDoesNotExist()
    }

    @Test
    fun sourceTrendShowsArrowDeltaMetaAndDescriptionUsingDisplayUnitFormatting() {
        val readAt = EPOCH_MS
        val display = homeDisplay(unit = DisplayUnit.MMOL_L)
        val deltaText = "+" + display.glucose.formatter.format(
            GlucoseValue.fromMgDl(7.2),
            DisplayUnit.MMOL_L,
        )
        assertEquals("+0.4\u00A0mmol/L", deltaText)
        val reading = mapHeaderReading(
            reading(readAt, mgDl = 124.0, source = SourceId.LOCAL_COMPANION),
            readAt + 3 * MINUTE_MS,
            display,
            sourceTrend = HeaderSourceTrend(arrowText = "\u2197", deltaText = deltaText),
        )
        showHeader(reading)
        composeRule.onNode(
            hasText("6.9") and
                hasText("mmol/L") and
                hasText("\u2197") and
                hasText(deltaText) and
                hasText("Companion · 3 min ago") and
                hasText("trend from source"),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Glucose 6.9 mmol/L, Companion, 3 minutes ago, trend from source",
        ).assertIsDisplayed()
    }

    @Test
    fun otherSourceShowsTheAgeOnlyWithoutASourceName() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(5),
                isOutOfRange = false,
                source = HomeHeaderSource.OTHER,
            ),
        )
        composeRule.onNode(
            hasText("124") and hasText("mg/dL") and hasText("5 min ago"),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Glucose 124 mg/dL, 5 minutes ago").assertIsDisplayed()
        composeRule.onNode(hasText("Companion", substring = true)).assertDoesNotExist()
        composeRule.onNode(hasText("fingerstick", substring = true)).assertDoesNotExist()
    }

    @Test
    fun manualFingerstickTwoHoursOldKeepsThePlainHeaderLook() {
        val readAt = EPOCH_MS
        val reading = mapHeaderReading(
            reading(readAt, source = SourceId.MANUAL),
            readAt + 2 * HOUR_MS,
            homeDisplay(),
        )
        showHeader(reading)
        composeRule.onNode(
            hasText("124") and hasText("mg/dL") and hasText("fingerstick · 2 h ago"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Last value 2 h ago").assertDoesNotExist()
        composeRule.onNodeWithText("No CGM data for 2 h").assertDoesNotExist()
        composeRule.onNode(hasText("stale")).assertDoesNotExist()
    }

    @Test
    fun freshReadingAt14MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(14, DisplayUnit.MMOL_L))
        composeRule.onNode(
            hasText("6.9") and hasText("mmol/L") and hasText("Companion · 14 min ago"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("stale").assertDoesNotExist()
    }

    @Test
    fun staleReadingAt16MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(16, DisplayUnit.MMOL_L))
        composeRule.onNode(
            hasText("6.9") and hasText("mmol/L") and hasText("stale"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 16 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Last value 16 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("waiting for a new value").assertIsDisplayed()
    }

    @Test
    fun noDataAt61MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(61, DisplayUnit.MMOL_L))
        composeRule.onNode(
            hasText("—") and hasText("mmol/L"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 1 h 1 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("No CGM data for 1 h 1 min").assertIsDisplayed()
    }

    @Test
    fun trailingSlotRendersAfterTheValue() {
        showHeader(
            HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
            trailing = { Text("Level B badge") },
        )
        composeRule.onNodeWithText("Level B badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun noReadingKeepsThePlaceholder() {
        showHeader(null)
        composeRule.onNode(
            hasText("—") and hasText("No readings yet"),
        ).assertIsDisplayed()
    }

    private fun mappedAtMinutes(minutes: Int, unit: DisplayUnit): HomeHeaderReading =
        mapHeaderReading(
            reading(EPOCH_MS, source = SourceId.LOCAL_COMPANION),
            EPOCH_MS + minutes * MINUTE_MS,
            homeDisplay(unit = unit),
        )

    private fun reading(
        utcEpochMs: Long,
        mgDl: Double = 124.0,
        source: SourceId = SourceId.MANUAL,
    ): GlucoseReading = GlucoseReading(
        id = "reading-$utcEpochMs-$source",
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun showHeader(
        reading: HomeHeaderReading?,
        onRefresh: (() -> Unit)? = null,
        onOpenSources: (() -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseHeader(
                    reading = reading,
                    showNoReading = reading == null,
                    onRefresh = onRefresh,
                    onOpenSources = onOpenSources,
                    slots = HeaderSlots(trailing = trailing),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val EPOCH_MS = 1_800_000_000_000L
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
