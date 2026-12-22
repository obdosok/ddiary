package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InsulinUnits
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
class SettingsStartScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val routes = mutableListOf<SettingsRoute>()
    private var allowTaps = 0

    @Test
    fun storeShowsEightRowsInThreeGroupsAndNoFullRow() {
        show()
        listOf("Diabetes", "Data", "App").forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        listOf("Insulins", "Food and AI", "Data sources", "Background, widget and watch", "Display and language")
            .forEach { composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed().assertHasClickAction() }
        composeRule.onNodeWithText("About ddiary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Range and alerts").assertDoesNotExist()
        composeRule.onNodeWithText("Forecast and model").assertDoesNotExist()
    }

    @Test
    fun everyRowOpensItsRoute() {
        show()
        val expected = listOf(
            "Insulins" to SettingsRoute.INSULINS,
            "Food and AI" to SettingsRoute.AI,
            "Data sources" to SettingsRoute.DATA_SOURCES,
            "Background, widget and watch" to SettingsRoute.BACKGROUND,
            "Display and language" to SettingsRoute.DISPLAY,
            "About ddiary" to SettingsRoute.APP,
        )
        expected.forEach { (title, _) -> composeRule.onNodeWithText(title).performScrollTo().performClick() }
        assertEquals(expected.map { it.second }, routes)
    }

    @Test
    fun foodAndAiOpensTheSectionWhenTheAppSuppliesRowsBelowTheAiRow() {
        show(appInfo = appInfo(foodAiRows = {}))
        composeRule.onNodeWithText("Food and AI").performScrollTo().performClick()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.FOOD_AI), routes)
    }

    @Test
    fun rowsReadTheirSummariesAsOneNodeOfAtLeast48Dp() {
        val schedule = BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0))))
        show(
            state = SettingsUiState(
                displayUnit = DisplayUnit.MMOL_L,
                visibleInsulinNames = listOf("Fiasp", "Tresiba", "Lantus"),
                basalSchedule = schedule,
                background = BackgroundUiState(enabled = true, notificationsAllowed = false),
            ),
        )
        composeRule.onNodeWithText("Insulins")
            .assertHeightIsAtLeast(48.dp)
            .assertTextContains("Fiasp, Tresiba · Basal 3:00 PM")
        composeRule.onNodeWithText("Display and language").performScrollTo()
            .assertTextContains("mmol/L · English")
        composeRule.onNodeWithText("Background, widget and watch").performScrollTo()
            .assertTextContains("On · notifications not allowed")
        composeRule.onNodeWithText("About ddiary").performScrollTo().assertTextContains("0.1.0")
    }

    @Test
    fun fullRowsAppearWithTheirSummariesAndOpenTheirTargets() {
        var modelOpened = 0
        show(
            appInfo = appInfo(
                rangeAlerts = SettingsRangeAlerts("70–180 mg/dL · alerts on", alertsOn = true) {},
                forecastModel = SettingsLinkEntry("ISF default · carbs default") { modelOpened += 1 },
            ),
        )
        composeRule.onNodeWithText("Range and alerts")
            .assertTextContains("70–180 mg/dL · alerts on")
            .performClick()
        composeRule.onNodeWithText("Forecast and model")
            .assertTextContains("ISF default · carbs default")
            .performClick()
        assertEquals(listOf<SettingsRoute>(SettingsRoute.RANGE_ALERTS), routes)
        assertEquals(1, modelOpened)
    }

    @Test
    fun theWarningNamesAlertsAndTurnsOnNotificationsThroughTheExistingAction() {
        show(
            state = SettingsUiState(background = BackgroundUiState(enabled = false, notificationsAllowed = false)),
            appInfo = appInfo(rangeAlerts = SettingsRangeAlerts("x", alertsOn = true) {}),
        )
        composeRule.onNodeWithText("Notifications are off: alerts will not arrive").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, allowTaps)
    }

    @Test
    fun theWarningSaysTheReadingIsNotShownForBackgroundUpdatesOnly() {
        show(state = SettingsUiState(background = BackgroundUiState(enabled = true, notificationsAllowed = false)))
        composeRule.onNodeWithText("Notifications are off: the reading is not shown").assertIsDisplayed()
    }

    @Test
    fun noWarningWhenNotificationsAreAllowed() {
        show(state = SettingsUiState(background = BackgroundUiState(enabled = true, notificationsAllowed = true)))
        composeRule.onNodeWithText("Turn on").assertDoesNotExist()
    }

    @Test
    fun rowsStayReadableAtDoubleFontScale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = true) {
                    settingsStartScreen(
                        state = SettingsUiState(),
                        actions = SettingsActions(onDisplayUnitSelected = {}),
                        appInfo = appInfo(),
                        contentPadding = PaddingValues(),
                        scrollState = rememberScrollState(),
                    )
                }
            }
        }
        composeRule.onNodeWithText("Background, widget and watch").performScrollTo()
            .assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    private fun appInfo(
        rangeAlerts: SettingsRangeAlerts? = null,
        forecastModel: SettingsLinkEntry? = null,
        foodAiRows: (@Composable () -> Unit)? = null,
    ) = SettingsAppInfo(
        language = SettingsLanguage("English"),
        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
        rangeAlerts = rangeAlerts,
        forecastModel = forecastModel,
        foodAiRows = foodAiRows,
    )

    private fun show(state: SettingsUiState = SettingsUiState(), appInfo: SettingsAppInfo = appInfo()) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                settingsStartScreen(
                    state = state,
                    actions = SettingsActions(
                        onDisplayUnitSelected = {},
                        onRouteChange = { routes += it },
                        background = BackgroundActions(onAllowNotifications = { allowTaps += 1 }),
                    ),
                    appInfo = appInfo,
                    contentPadding = PaddingValues(),
                    scrollState = rememberScrollState(),
                )
            }
        }
        composeRule.waitForIdle()
    }
}
