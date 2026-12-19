package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val insulinEdits = mutableListOf<String?>()

    @Test
    fun showsBothUnitOptionsWithTheStoredOneSelectedAndSemanticHeadings() {
        showSettings(SettingsUiState(displayUnit = DisplayUnit.MMOL_L))
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        composeRule.onNodeWithText("Settings").assert(heading)
        composeRule.onNodeWithText("General").assert(heading)
        composeRule.onNodeWithText("Other").assert(heading)
        composeRule.onNodeWithText("Insulins").assert(heading)
        composeRule.onNodeWithText("mmol/L")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed().assertIsNotSelected()
    }

    @Test
    fun tappingMmolCallsTheAction() {
        var selected: DisplayUnit? = null
        showSettings(onDisplayUnitSelected = { selected = it })
        composeRule.onNodeWithText("mmol/L").performClick()
        composeRule.waitForIdle()
        assertEquals(DisplayUnit.MMOL_L, selected)
    }

    @Test
    fun theErrorBannerShowsWhenTheSaveFails() {
        showSettings(SettingsUiState(saveError = true))
        composeRule.onNodeWithText("Couldn't save the setting.")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun theUnitsControlWrapsUnderTheLabelAtLargeFontScale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    settingsScreen(
                        state = SettingsUiState(),
                        actions = SettingsActions(onDisplayUnitSelected = {}),
                        route = SettingsRoute.LIST,
                        appInfo = SettingsAppInfo(
                            language = SettingsLanguage("English"),
                            about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                        ),
                        contentPadding = PaddingValues(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val label = composeRule.onNodeWithText("Glucose units", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val value = composeRule.onNodeWithText("mmol/L", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(value.top >= label.bottom, "value $value should wrap under label $label")
    }

    @Test
    fun theLanguageRowIsClickableWhenTheAppLanguageIsKnown() {
        var clicks = 0
        showSettings(language = SettingsLanguage("English"), onLanguageClick = { clicks += 1 })
        composeRule.onNodeWithText("English")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun belowAndroid13TheLanguageRowShowsThePhoneLanguageAndIsNotClickable() {
        var clicks = 0
        showSettings(language = null, onLanguageClick = { clicks += 1 })
        composeRule.onNodeWithText("Uses the phone language")
            .assertIsDisplayed()
            .assertTextContains("Language")
            .assertHasNoClickAction()
        composeRule.onNodeWithText("Language").performClick()
        composeRule.waitForIdle()
        assertEquals(0, clicks)
    }

    @Test
    fun eachRowReadsItsLabelAndValueAsOneNode() {
        showSettings(language = SettingsLanguage("English"))
        composeRule.onNodeWithText("Language")
            .assertTextContains("English")
            .assertHasClickAction()
        composeRule.onNodeWithText("Glucose units").assertIsDisplayed()
        composeRule.onNodeWithText("About ddiary")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theAboutRowOpensAboutThroughTheRouteCallback() {
        val routes = mutableListOf<SettingsRoute>()
        showSettings(onRouteChange = { routes += it })
        composeRule.onNodeWithText("About ddiary").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.ABOUT), routes)
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        composeRule.onNodeWithText("ddiary").assertIsDisplayed().assert(heading)
        composeRule.onNodeWithText("0.1.0").assertIsDisplayed()
        composeRule.onNodeWithText("Not a medical device.").assertIsDisplayed()
        composeRule.onNodeWithText("General").assertDoesNotExist()
        composeRule.onNodeWithText("About ddiary").assertDoesNotExist()
    }

    @Test
    fun theInsulinsSectionShowsTheCatalogSummaryAndOpensTheCatalog() {
        val routes = mutableListOf<SettingsRoute>()
        showSettings(
            state = SettingsUiState(visibleInsulinNames = listOf("Fiasp", "Tresiba", "Lantus")),
            onRouteChange = { routes += it },
        )
        composeRule.onNodeWithText("Insulins").assertIsDisplayed()
        composeRule.onNodeWithText("Catalog")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertTextContains("Fiasp, Tresiba + 1")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.CATALOG), routes)
        composeRule.onNodeWithText("Bolus").assertIsDisplayed()
        composeRule.onNodeWithText("Insulins").assertDoesNotExist()
        composeRule.onNodeWithText("Add insulin").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<String?>(null), insulinEdits)
    }

    @Test
    fun theInsulinsSectionUsesTheShortSummaryForTwoVisibleNames() {
        showSettings(state = SettingsUiState(visibleInsulinNames = listOf("Fiasp", "Tresiba")))
        composeRule.onNodeWithText("Catalog")
            .assertIsDisplayed()
            .assertTextContains("Fiasp, Tresiba")
        composeRule.onNodeWithText("Fiasp, Tresiba", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp, Tresiba + 0").assertDoesNotExist()
    }

    @Test
    fun theInsulinsSectionShowsTheLocalizedSitesSummaryAndOpensTheSitesScreen() {
        val routes = mutableListOf<SettingsRoute>()
        val sites = listOf(
            InjectionSiteOption(InjectionSite.ABDOMEN, null, isBuiltIn = true, isHidden = false),
            InjectionSiteOption(InjectionSite.THIGH, null, isBuiltIn = true, isHidden = false),
            InjectionSiteOption(InjectionSite.ARM, null, isBuiltIn = true, isHidden = false),
            InjectionSiteOption(InjectionSite("site-1"), "Lipodystrophy zone", isBuiltIn = false, isHidden = false),
        )
        showSettings(
            state = SettingsUiState(sites = InjectionSitesUiState(sites = sites)),
            onRouteChange = { routes += it },
        )
        composeRule.onNodeWithText("Injection sites")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextContains("Abdomen, Thigh, Arm, Lipodystrophy zone")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.SITES), routes)
        composeRule.onNodeWithText("Default site for NFC pen imports").assertIsDisplayed()
    }

    @Test
    fun theBasalScheduleRowShowsOffReadsItsLabelAndValueAndOpensTheSchedule() {
        val routes = mutableListOf<SettingsRoute>()
        showSettings(onRouteChange = { routes += it })
        composeRule.onNodeWithText("Basal schedule")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .assertTextContains("Off · Set up a reminder")
            .performClick()
        composeRule.waitForIdle()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.BASAL_SCHEDULE), routes)
    }

    @Test
    fun theBasalScheduleRowShowsTheOnceSummaryWithTimeAndUnroundedDose() {
        val schedule = BasalSchedule(
            "tresiba",
            listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75))),
        )
        showSettings(state = SettingsUiState(basalSchedule = schedule))
        composeRule.onNodeWithText("Basal schedule")
            .assertIsDisplayed()
            .assertTextContains("1× a day · 3:00\u202FPM · 13.75 U")
    }

    @Test
    fun fullSectionsSlotRendersBeforeTheOtherGroup() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                settingsScreen(
                    state = SettingsUiState(),
                    actions = SettingsActions(onDisplayUnitSelected = {}),
                    route = SettingsRoute.LIST,
                    appInfo = SettingsAppInfo(
                        language = SettingsLanguage("English"),
                        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                        fullSections = { Text("Full edition slot") },
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Other").performScrollTo()
        val other = composeRule.onNodeWithText("Other").fetchSemanticsNode().boundsInRoot
        val extra = composeRule.onNodeWithText("Full edition slot")
        extra.assertIsDisplayed()
        val extraBounds = extra.fetchSemanticsNode().boundsInRoot
        assertTrue(extraBounds.bottom <= other.top, "slot $extraBounds should render above Other $other")
    }

    @Test
    fun dataSourceRowsSlotRendersAfterTheLevelARowsAndBeforeTheNfcPens() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                settingsScreen(
                    state = SettingsUiState(),
                    actions = SettingsActions(onDisplayUnitSelected = {}),
                    route = SettingsRoute.LIST,
                    appInfo = SettingsAppInfo(
                        language = SettingsLanguage("English"),
                        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                        dataSourceRows = { Text("Extra source row") },
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Extra source row").performScrollTo().assertIsDisplayed()
        val later = composeRule.onNodeWithText("Nightscout, xDrip+, Health Connect")
            .fetchSemanticsNode().boundsInRoot
        val extra = composeRule.onNodeWithText("Extra source row").fetchSemanticsNode().boundsInRoot
        assertTrue(later.bottom <= extra.top, "slot $extra should render below $later")
    }

    @Test
    fun otherHeadingDirectlyFollowsTheAiGroupWithoutFullSections() {
        showSettings()
        composeRule.onNodeWithText("Other").performScrollTo()
        val lastSectionRow = composeRule
            .onNodeWithText("Not set up")
            .fetchSemanticsNode()
            .boundsInRoot
        val other = composeRule.onNodeWithText("Other").fetchSemanticsNode().boundsInRoot
        val expectedGap = with(composeRule.density) { DdiaryDimensions.sectionGap.toPx() }
        assertEquals(
            expectedGap,
            other.top - lastSectionRow.bottom,
            1f,
            "Other $other should directly follow the AI row $lastSectionRow",
        )
    }

    @Test
    fun theBasalScheduleRowShowsTheTwiceSummaryWithBothTimes() {
        val schedule = BasalSchedule(
            "tresiba",
            listOf(
                ScheduledBasalDose(15 * 60, InsulinUnits(14.0)),
                ScheduledBasalDose(3 * 60, InsulinUnits(12.5)),
            ),
        )
        showSettings(state = SettingsUiState(basalSchedule = schedule))
        composeRule.onNodeWithText("Basal schedule")
            .assertIsDisplayed()
            .assertTextContains("2× a day · 3:00\u202FAM, 3:00\u202FPM")
    }

    private fun showSettings(
        state: SettingsUiState = SettingsUiState(),
        language: SettingsLanguage? = SettingsLanguage("English"),
        onDisplayUnitSelected: (DisplayUnit) -> Unit = {},
        onLanguageClick: () -> Unit = {},
        onRouteChange: (SettingsRoute) -> Unit = {},
    ) {
        insulinEdits.clear()
        composeRule.setContent {
            var route by remember { mutableStateOf<SettingsRoute.Screen>(SettingsRoute.LIST) }
            DdiaryTheme(darkTheme = false) {
                settingsScreen(
                    state = state,
                    actions = SettingsActions(
                        onDisplayUnitSelected = onDisplayUnitSelected,
                        onLanguageClick = onLanguageClick,
                        onRouteChange = { next ->
                            if (next is SettingsRoute.Screen) route = next
                            onRouteChange(next)
                        },
                        onInsulinEdit = { insulinEdits += it },
                    ),
                    route = route,
                    appInfo = SettingsAppInfo(
                        language = language,
                        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
    }
}
