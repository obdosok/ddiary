package com.ddiary.ui.screen.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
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
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.ddiaryColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
    fun freshCompanionReadingUnderFiveMinutesShowsNoAgeOnTheCard() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(3),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
            ),
        )
        composeRule.onNode(hasText("124")).assertIsDisplayed()
        composeRule.onNode(hasText("3 min", substring = true)).assertDoesNotExist()
        composeRule.onNodeWithText("mg/dL").assertDoesNotExist()
        composeRule.onNodeWithText("Companion · 3 min ago").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Glucose 124 mg/dL, Companion, 3 minutes ago")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 3 min ago").assertIsDisplayed()
    }

    @Test
    fun infoPopupListsUnitSourceTrendOriginAndMetaLines() {
        val readAt = EPOCH_MS
        val display = homeDisplay(unit = DisplayUnit.MMOL_L)
        val deltaWithUnit = "+" + display.glucose.formatter.format(
            GlucoseValue.fromMgDl(7.2),
            DisplayUnit.MMOL_L,
        )
        assertEquals("+0.4\u00A0mmol/L", deltaWithUnit)
        val reading = mapHeaderReading(
            reading(readAt, mgDl = 124.0, source = SourceId.LOCAL_COMPANION),
            readAt + 3 * MINUTE_MS,
            display,
            sourceTrend = HeaderSourceTrend(arrowText = "\u2197", deltaText = deltaWithUnit),
        )
        showHeader(reading, meta = { Text("extra meta line") })
        composeRule.onNode(hasText("6.9") and hasText("\u2197") and hasText("+0.4 in 5 min"))
            .assertIsDisplayed()
        composeRule.onNodeWithText("mmol/L").assertDoesNotExist()
        composeRule.onNodeWithText("Companion · 3 min ago").assertDoesNotExist()
        composeRule.onNodeWithText("trend from source").assertDoesNotExist()
        composeRule.onNodeWithText("extra meta line").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Glucose 6.9 mmol/L, Companion, 3 minutes ago, trend from source",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 3 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("trend from source").assertIsDisplayed()
        composeRule.onNodeWithText("extra meta line").assertIsDisplayed()
    }

    @Test
    fun infoPopupStaysOpenAcrossRecomposition() {
        val tick = mutableStateOf(0)
        val reading = HomeHeaderReading(
            valueText = "124",
            unitText = "mg/dL",
            age = HomeAge.Minutes(3),
            isOutOfRange = false,
            source = HomeHeaderSource.COMPANION,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseHeader(
                    reading = reading,
                    showNoReading = false,
                    slots = HeaderSlots(trailing = { Text("tick ${tick.value}") }),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("Companion · 3 min ago").assertIsDisplayed()
        composeRule.runOnIdle { tick.value += 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("tick 1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 3 min ago").assertIsDisplayed()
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
            hasText("124") and hasText("stale · 22 min"),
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
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 22 min ago").assertIsDisplayed()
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
        composeRule.onNode(hasText("—")).assertIsDisplayed()
        composeRule.onNode(hasText("3 h ago")).assertDoesNotExist()
        composeRule.onNodeWithText("mg/dL").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Glucose — mg/dL, Companion, 3 hours ago",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 3 h ago").assertIsDisplayed()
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
    fun otherSourceShowsTheLateAgeOnTheLineAndInThePopup() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(5),
                isOutOfRange = false,
                source = HomeHeaderSource.OTHER,
            ),
        )
        composeRule.onNode(hasText("124") and hasText("5 min ago")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Glucose 124 mg/dL, 5 minutes ago").assertIsDisplayed()
        composeRule.onNode(hasText("Companion", substring = true)).assertDoesNotExist()
        composeRule.onNode(hasText("fingerstick", substring = true)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onAllNodesWithText("5 min ago").assertCountEquals(2)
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
        composeRule.onNode(hasText("124") and hasText("2 h ago")).assertIsDisplayed()
        composeRule.onNodeWithText("Last value 2 h ago").assertDoesNotExist()
        composeRule.onNodeWithText("No CGM data for 2 h").assertDoesNotExist()
        composeRule.onNode(hasText("stale")).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("fingerstick · 2 h ago").assertIsDisplayed()
    }

    @Test
    fun freshReadingAt14MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(14, DisplayUnit.MMOL_L))
        composeRule.onNode(hasText("6.9") and hasText("14 min ago")).assertIsDisplayed()
        composeRule.onNodeWithText("mmol/L").assertDoesNotExist()
        composeRule.onNodeWithText("stale").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 14 min ago").assertIsDisplayed()
    }

    @Test
    fun staleReadingAt16MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(16, DisplayUnit.MMOL_L))
        composeRule.onNode(
            hasText("6.9") and hasText("stale · 16 min"),
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed()
        composeRule.onNodeWithText("Companion · 16 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Last value 16 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("waiting for a new value").assertIsDisplayed()
    }

    @Test
    fun noDataAt61MinutesFormatsMmolL() {
        showHeader(mappedAtMinutes(61, DisplayUnit.MMOL_L))
        composeRule.onNode(hasText("—")).assertIsDisplayed()
        composeRule.onNodeWithText("mmol/L").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed()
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
        composeRule.onNodeWithContentDescription("Source and trend").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp")
    fun headerCardCentresValueAndArrowWithTheLineUnderAndInfoInTheTopRightCorner() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(5),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
            ),
            trailing = { Text("\u2197") },
        )
        val density = composeRule.density
        val value = composeRule.onNodeWithText("124", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val arrow = composeRule.onNodeWithText("\u2197", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val line = composeRule.onNodeWithText("5 min ago", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val info = composeRule.onNodeWithContentDescription("Source and trend")
            .fetchSemanticsNode().boundsInRoot
        val cardWidth = with(density) { 360.dp.toPx() }
        val target = with(density) { 48.dp.toPx() }
        val tolerance = with(density) { 8.dp.toPx() }
        assertTrue(value.right <= arrow.left + 0.5f, "the arrow must follow the value")
        assertEquals(cardWidth / 2, (value.left + arrow.right) / 2, tolerance, "value and arrow are centred")
        assertTrue(line.top >= value.bottom - tolerance, "the line must sit under the value")
        assertEquals(cardWidth / 2, (line.left + line.right) / 2, tolerance, "the line is centred")
        assertEquals(cardWidth, info.right, tolerance, "info button must sit at the card's right edge")
        assertTrue(info.top <= tolerance, "info button must sit at the card's top edge")
        assertTrue(info.width >= target - 0.5f, "info target width ${info.width} must be at least 48 dp")
        assertTrue(info.height >= target - 0.5f, "info target height ${info.height} must be at least 48 dp")
        composeRule.onNodeWithText("mg/dL").assertDoesNotExist()
    }

    @Test
    fun staleLineIsWarningStyleNotErrorColourAndTheValueIsMuted() {
        showHeader(
            HomeHeaderReading(
                valueText = "124",
                unitText = "mg/dL",
                age = HomeAge.Minutes(22),
                isOutOfRange = false,
                source = HomeHeaderSource.COMPANION,
                freshness = HomeHeaderFreshness.STALE,
            ),
        )
        val line = textLayout(composeRule.onNodeWithText("stale · 22 min", useUnmergedTree = true))
        val value = textLayout(composeRule.onNodeWithText("124", useUnmergedTree = true))
        val lineColor = line.layoutInput.style.color
        assertEquals(DdiaryColors.from(ddiaryColorScheme(darkTheme = false)).warning, lineColor)
        assertFalse(lineColor == ddiaryColorScheme(darkTheme = false).error, "stale must never use the error colour")
        assertEquals(ddiaryColorScheme(darkTheme = false).onSurfaceVariant, value.layoutInput.style.color)
    }

    @Test
    fun lateAgeStartsAtExactlyFiveMinutes() {
        val shown = mutableStateOf(mappedAtMinutes(4, DisplayUnit.MG_DL))
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseHeader(reading = shown.value, showNoReading = false)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("4 min ago")).assertDoesNotExist()
        composeRule.runOnIdle { shown.value = mappedAtMinutes(5, DisplayUnit.MG_DL) }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("5 min ago")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp")
    fun headerLineWrapsAtFontScale2On360DpWithoutClipping() {
        val reading = HomeHeaderReading(
            valueText = "124",
            unitText = "mg/dL",
            age = HomeAge.Minutes(22),
            isOutOfRange = false,
            source = HomeHeaderSource.COMPANION,
            freshness = HomeHeaderFreshness.STALE,
            sourceTrend = HeaderSourceTrend(arrowText = "\u2197", deltaText = "+4\u00A0mg/dL"),
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    glucoseHeader(
                        reading = reading,
                        showNoReading = false,
                        onRefresh = {},
                        onOpenSources = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val value = composeRule.onNodeWithText("124", useUnmergedTree = true)
        value.assertIsDisplayed()
        val valueLayout = textLayout(value)
        assertTrue(
            valueLayout.size.width >= valueLayout.multiParagraph.maxIntrinsicWidth - 0.5f,
            "the value must not be clipped: width ${valueLayout.size.width} " +
                "is below intrinsic ${valueLayout.multiParagraph.maxIntrinsicWidth}",
        )
        val age = composeRule.onNodeWithText("stale · 22 min", useUnmergedTree = true)
        age.assertIsDisplayed()
        val ageLayout = textLayout(age)
        val ageBounds = age.fetchSemanticsNode().boundsInRoot
        assertTrue(
            ageBounds.left >= -0.5f && ageBounds.right <= with(composeRule.density) { 360.dp.toPx() } + 0.5f,
            "the stale line $ageBounds must stay inside the 360 dp card",
        )
        assertTrue(
            ageLayout.getLineRight(ageLayout.lineCount - 1) <= ageLayout.size.width + 0.5f,
            "the stale line must not be clipped",
        )
        val info = composeRule.onNodeWithContentDescription("Source and trend")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        val screenWidth = with(composeRule.density) { 360.dp.toPx() }
        val infoBounds = info.fetchSemanticsNode().boundsInRoot
        assertTrue(infoBounds.right <= screenWidth + 0.5f, "the info button must stay inside 360 dp")
        info.performClick()
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed()
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
        assertTrue(action?.invoke(results) == true, "text layout result must be available")
        return results.single()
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
        meta: (@Composable () -> Unit)? = null,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseHeader(
                    reading = reading,
                    showNoReading = reading == null,
                    onRefresh = onRefresh,
                    onOpenSources = onOpenSources,
                    slots = HeaderSlots(trailing = trailing, meta = meta),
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
